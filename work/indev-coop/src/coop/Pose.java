package coop;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

public final class Pose {
    public final float x, y, z, yaw, pitch, stride, phase, bodyYaw;

    public Pose(float x, float y, float z, float yaw, float pitch, float stride, float phase, float bodyYaw) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.stride = stride;
        this.phase = phase;
        this.bodyYaw = bodyYaw;
    }

    static Pose read(DataInputStream in) throws IOException {
        Pose pose = readUnchecked(in);
        if (!pose.isFinite()) throw new IOException("Invalid player position");
        return pose;
    }

    static Pose readUnchecked(DataInputStream in) throws IOException {
        return new Pose(in.readFloat(), in.readFloat(), in.readFloat(),
            in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat());
    }

    boolean isFinite() {
        return Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z)
            && Float.isFinite(yaw) && Float.isFinite(pitch) && Float.isFinite(stride)
            && Float.isFinite(phase) && Float.isFinite(bodyYaw);
    }

    void write(DataOutputStream out) throws IOException {
        out.writeFloat(x);
        out.writeFloat(y);
        out.writeFloat(z);
        out.writeFloat(yaw);
        out.writeFloat(pitch);
        out.writeFloat(stride);
        out.writeFloat(phase);
        out.writeFloat(bodyYaw);
    }

    float distanceSquared(float px, float py, float pz) {
        float dx = x - px, dy = y - py, dz = z - pz;
        return dx * dx + dy * dy + dz * dz;
    }

}

