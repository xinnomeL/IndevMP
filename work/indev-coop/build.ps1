param(
    [string] $Destination = (Join-Path $PSScriptRoot 'build'),
    [string] $JdkBin = ((Get-Command jar.exe -ErrorAction Stop).Source | Split-Path),
    [ValidateSet('20091223-1459','20091231-2255','20100104-2258','20100110','20100124-2310','20100125','20100128-2304','20100129-1452','20100130','20100131-2244','20100201-0025','20100201-2227','20100202-2330','20100206-2103','20100207-1101','20100207-1703','20100212-1210','20100212-1622','20100213','20100214','20100218-0016','20100219','20100223')] [string] $GameVersion = '20100131-2244',
    [string] $Release,
    [switch] $ClientOnly
)
$ErrorActionPreference = 'Stop'
$build = Join-Path $PSScriptRoot 'build'
$classes = Join-Path $build "client-$GameVersion"
$serverClasses = Join-Path $build "server-$GameVersion"
$profile = Join-Path $build "profile-$GameVersion"
New-Item -ItemType Directory -Force $build, $classes, $serverClasses, $profile, $Destination | Out-Null
$buildId = "in-$GameVersion"
Set-Content -LiteralPath (Join-Path $profile 'indevmp-build.txt') -Value $buildId -Encoding ascii
$metadata = Get-Content (Join-Path $PSScriptRoot 'resources/fabric.mod.json') -Raw | ConvertFrom-Json
$metadata.depends.minecraft = "0.31." + $GameVersion.Replace('-', '-t')
if ($GameVersion -match '^([0-9]{8})-([0-9]{4})$') {
    $metadata.depends.minecraft = @($metadata.depends.minecraft, "0.31.$($Matches[1])-$([int]$Matches[2])")
}
$earlyReleases = @{ '20091223-1459' = '0.29.0'; '20091231-2255' = '0.28.0'; '20100104-2258' = '0.27.2'; '20100110' = '0.26.2'; '20100124-2310' = '0.25.1'; '20100125' = '0.24.1'; '20100128-2304' = '0.23.0'; '20100129-1452' = '0.22.0'; '20100130' = '0.21.0' }
if ($earlyReleases.ContainsKey($GameVersion)) {
    $metadata.version = $earlyReleases[$GameVersion]
    $mixins = Get-Content (Join-Path $PSScriptRoot 'resources/indevmp.mixins.json') -Raw | ConvertFrom-Json
    $mixins.client = @($mixins.client | Where-Object { $_ -ne 'TitleHooks' }) + 'StartClickHooks'
    if ($GameVersion -eq '20091223-1459') {
        $mixins.client = @($mixins.client | Where-Object { $_ -ne 'RendererHooks' }) + 'CreativeSceneHooks'
    }
    if ($GameVersion -in @('20100104-2258','20100110')) {
        $mixins.client += 'EarlyOpenALHooks'
    }
    [System.IO.File]::WriteAllText((Join-Path $profile 'indevmp.mixins.json'), ($mixins | ConvertTo-Json -Depth 5))
} else {
    Copy-Item (Join-Path $PSScriptRoot 'resources/indevmp.mixins.json') $profile
}
if ($Release) { $metadata.version = $Release }
$metadata.description = "Multiplayer for Minecraft Indev $GameVersion (Ornithe Calamus generation 2)."
[System.IO.File]::WriteAllText((Join-Path $profile 'fabric.mod.json'), ($metadata | ConvertTo-Json -Depth 5))

$mixin = Join-Path $build 'sponge-mixin-0.17.4+mixin.0.8.7.jar'
$lwjgl = Join-Path $build 'lwjgl-2.9.4+legacyfabric.15.jar'

function Get-Dependency($url, $file, $sha1) {
    if (!(Test-Path -LiteralPath $file)) {
        curl.exe -fsSL --retry 2 -o $file $url
        if ($LASTEXITCODE) { throw "Download failed: $url" }
    }
    if ((Get-FileHash -LiteralPath $file -Algorithm SHA1).Hash -ne $sha1) {
        throw "Checksum mismatch: $file"
    }
}

Get-Dependency 'https://maven.fabricmc.net/net/fabricmc/sponge-mixin/0.17.4+mixin.0.8.7/sponge-mixin-0.17.4+mixin.0.8.7.jar' $mixin '5f66cc9f59b8efaa942155a3d5a30599bf6640dd'
Get-Dependency 'https://maven.legacyfabric.net/org/lwjgl/lwjgl/lwjgl/2.9.4+legacyfabric.15/lwjgl-2.9.4+legacyfabric.15.jar' $lwjgl '4aa4a428a0af94c82d4cb700708733a9d448c8d7'

$allSources = Get-ChildItem (Join-Path $PSScriptRoot 'src') -Recurse -Filter '*.java'
$serverOnly = @('DedicatedServer.java','ServerWorld.java','ChunkWorld.java','IndevWorld.java','LegacyTerrain.java','FiniteTerrain.java','NativeIndev.java','IndevMenu.java','MenuTransfer.java','NativeTickBridge.java','NativeProjection.java','ServerProperties.java','ServerLog.java','GameJarLocator.java')
$source = ($allSources | Where-Object Name -NotIn $serverOnly).FullName
& (Join-Path $JdkBin 'javac.exe') --release 8 -proc:none -cp "$mixin;$lwjgl" -d $classes @source
if ($LASTEXITCODE) { throw 'javac failed' }
$jar = Join-Path $Destination "indevmp-client-$($metadata.version)-$GameVersion.jar"
& (Join-Path $JdkBin 'jar.exe') cf $jar -C $classes . -C $profile .
if ($LASTEXITCODE) { throw 'jar failed' }
Write-Output $jar
if ($ClientOnly) { return }

$asm = Join-Path $build 'asm-9.10.1.jar'
$commons = Join-Path $build 'asm-commons-9.10.1.jar'
Get-Dependency 'https://maven.fabricmc.net/org/ow2/asm/asm/9.10.1/asm-9.10.1.jar' $asm 'ada2141c0cc52ee8f5c48cd5fa4ce0e794f22236'
Get-Dependency 'https://maven.fabricmc.net/org/ow2/asm/asm-commons/9.10.1/asm-commons-9.10.1.jar' $commons '4229e4c55fd8e01c23f9fe9884075cc628aacc50'
$serverSources = ($allSources | Where-Object Name -In ($serverOnly + @('Peer.java','Pose.java','Wire.java','StackData.java','EntityKind.java','MenuKind.java','BuildProfile.java'))).FullName
& (Join-Path $JdkBin 'javac.exe') --release 8 -proc:none -cp "$asm;$commons" -d $serverClasses @serverSources
if ($LASTEXITCODE) { throw 'Server javac failed' }
$asmClasses = (New-Item -ItemType Directory -Force (Join-Path $build 'asm-classes')).FullName
Push-Location $asmClasses
try {
    & (Join-Path $JdkBin 'jar.exe') xf $asm org/objectweb/asm
    if ($LASTEXITCODE) { throw 'Extracting ASM failed' }
    & (Join-Path $JdkBin 'jar.exe') xf $commons org/objectweb/asm/commons
    if ($LASTEXITCODE) { throw 'Extracting ASM Commons failed' }
} finally {
    Pop-Location
}
$serverJar = Join-Path $Destination "indevmp-server-$($metadata.version)-$GameVersion.jar"
& (Join-Path $JdkBin 'jar.exe') cfe $serverJar coop.DedicatedServer -C $serverClasses . -C $asmClasses org -C $PSScriptRoot ASM-LICENSE.txt -C $PSScriptRoot native-mappings -C $profile indevmp-build.txt
if ($LASTEXITCODE) { throw 'Server jar failed' }
Write-Output $serverJar
