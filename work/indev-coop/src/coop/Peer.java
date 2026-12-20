package coop;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

final class Peer implements AutoCloseable {
    static final int MAX_FRAME = 64 * 1024 * 1024 + 256;

    final ArrayBlockingQueue<byte[]> incoming = new ArrayBlockingQueue<>(64);
    private final ArrayBlockingQueue<byte[]> outgoing;
    private final AtomicReference<byte[]> newestEntities = new AtomicReference<>();
    private final AtomicReference<byte[]> newestSteves = new AtomicReference<>();
    private final AtomicReference<byte[]> newestPoses = new AtomicReference<>();
    private final AtomicReference<byte[]> newestClock = new AtomicReference<>();
    private final Semaphore outgoingReady = new Semaphore(0);
    private final Socket socket;
    private final int maxIncoming;
    private final String gameBuild;
    private final String project;
    volatile boolean closed;

    Peer(Socket socket, int maxIncoming, String gameBuild) throws IOException {
        this(socket, maxIncoming, gameBuild, 64);
    }

    Peer(Socket socket, int maxIncoming, String gameBuild, int outgoingCapacity) throws IOException {
        this.socket = socket;
        this.maxIncoming = maxIncoming;
        this.gameBuild = gameBuild;
        project = BuildProfile.CURRENT.multiplayerName();
        outgoing = new ArrayBlockingQueue<>(outgoingCapacity);
        socket.setTcpNoDelay(true);
        socket.setKeepAlive(true);
        socket.setSoTimeout(15000);
        start("indevmp-read", this::read);
        start("indevmp-write", this::write);
    }

    void send(byte[] frame) {
        if (closed) return;
        if (!outgoing.offer(frame)) {
            System.err.println("[" + project + "] Peer fell behind");
            close();
        } else {
            outgoingReady.release();
        }
    }

    void sendLatest(byte[] frame) {
        if (closed) return;
        AtomicReference<byte[]> slot = frame[0] == Wire.ENTITIES ? newestEntities
            : frame[0] == Wire.STEVE_MOBS ? newestSteves
            : frame[0] == Wire.WORLD_TIME ? newestClock : newestPoses;
        if (slot.getAndSet(frame) == null) outgoingReady.release();
    }

    boolean canQueueBulk() {
        return !closed && outgoing.size() < 8;
    }

    private void read() throws IOException, InterruptedException {
        DataInputStream input = new DataInputStream(new InflaterInputStream(
            new BufferedInputStream(socket.getInputStream())));
        if (input.readInt() != Wire.REVISION || !gameBuild.equals(input.readUTF())) {
            throw new IOException("Incompatible " + project + " client");
        }
        socket.setSoTimeout(0);
        boolean limitBlockUse = gameBuild.startsWith("inf-") && maxIncoming <= 256;
        long lastBlockUse = System.nanoTime() - Wire.TICK_NANOS;
        while (!closed) {
            int first;
            try {
                first = input.readUnsignedByte();
            } catch (EOFException disconnected) {
                // A peer can close the socket between packets without finishing the ZLIB stream.
                return;
            }
            int size = first << 24 | input.readUnsignedByte() << 16
                | input.readUnsignedByte() << 8 | input.readUnsignedByte();
            if (size < 1 || size > maxIncoming) {
                throw new IOException("Invalid frame length");
            }
            byte[] frame = new byte[size];
            input.readFully(frame);
            if (limitBlockUse && size == 15 && (frame[0] & 255) == Wire.USE_ITEM_ON_BLOCK) {
                long now = System.nanoTime();
                if (now - lastBlockUse < Wire.TICK_NANOS) continue;
                lastBlockUse = now;
            }
            while (!closed && !incoming.offer(frame, 250, TimeUnit.MILLISECONDS)) {
                // Stop reading until the consumer catches up. TCP applies backpressure to the sender.
            }
        }
    }

    void clearLatest() {
        newestPoses.set(null);
        newestClock.set(null);
        newestEntities.set(null);
        newestSteves.set(null);
    }

    private void write() throws IOException, InterruptedException {
        Deflater compressor = new Deflater(1);
        try (DataOutputStream output = new DataOutputStream(new DeflaterOutputStream(
                new BufferedOutputStream(socket.getOutputStream()), compressor, true))) {
            output.writeInt(Wire.REVISION);
            output.writeUTF(gameBuild);
            output.flush();
            while (!closed) {
                if (!outgoingReady.tryAcquire(250, TimeUnit.MILLISECONDS)) continue;
                byte[] frame = outgoing.poll();
                if (frame == null) frame = newestPoses.getAndSet(null);
                if (frame == null) frame = newestClock.getAndSet(null);
                if (frame == null) frame = newestEntities.getAndSet(null);
                if (frame == null) frame = newestSteves.getAndSet(null);
                if (frame != null) {
                    output.writeInt(frame.length);
                    output.write(frame);
                    output.flush();
                }
            }
        } finally {
            compressor.end();
        }
    }

    private void start(String name, Worker worker) {
        Thread thread = new Thread(() -> {
            try {
                worker.run();
            } catch (IOException exception) {
                if (!closed) {
                    System.out.println("[" + project + "] Connection ended: " + exception);
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            } finally {
                close();
            }
        }, name);
        thread.setDaemon(true);
        thread.start();
    }

    String remoteAddress() {
        java.net.InetAddress address = socket.getInetAddress();
        return address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()
                ? null : address.getHostAddress();
    }

    @Override
    public void close() {
        closed = true;
        try {
            socket.close();
        } catch (IOException ignored) {
            // Closing is safe from either network thread.
        }
    }

    private interface Worker {
        void run() throws IOException, InterruptedException;
    }
}
