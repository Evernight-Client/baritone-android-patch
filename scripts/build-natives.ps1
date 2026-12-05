# Cross-compile nether-pathfinder for Android on Windows.
#
#   .\scripts\build-natives.ps1 -Ndk C:\path\to\android-ndk-r27c
#
# Optional:
#   -Versions 1.6,1.5,1.4.1,1.3.0,1.2,1.0
#   -Abis arm64-v8a,x86_64
#   -OutDir src/main/resources/assets/baritone_android_patch/natives
#
# Requires git, cmake and ninja on PATH (or pass -CMake / -Ninja).
param(
    [Parameter(Mandatory = $true)][string]$Ndk,
    [string]$Versions = '1.6,1.5,1.4.1,1.3.0,1.2,1.0',
    [string]$Abis = 'arm64-v8a,x86_64',
    [string]$OutDir = '',
    [string]$CMake = 'cmake',
    [string]$Ninja = 'ninja'
)

$ErrorActionPreference = 'Continue'
$Root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
if (-not $OutDir) { $OutDir = Join-Path $Root 'src/main/resources/assets/baritone_android_patch/natives' }
$Ndk = (Resolve-Path $Ndk).Path
$SrcRoot = Join-Path $Root 'build/npf-src'
$BinRoot = Join-Path $Root 'build/npf-build'
$Probe = Join-Path $Root 'native/probe/bap_probe.cpp'
$Strip = Join-Path $Ndk 'toolchains/llvm/prebuilt/windows-x86_64/bin/llvm-strip.exe'
$Ninja = (Resolve-Path $Ninja).Path
if (Test-Path $CMake) { $CMake = (Resolve-Path $CMake).Path }
New-Item -ItemType Directory -Force -Path $OutDir, $SrcRoot, $BinRoot | Out-Null

foreach ($version in $Versions.Split(',')) {
    $version = $version.Trim()
    if (-not $version) { continue }
    $tag = "v$version"
    $src = Join-Path $SrcRoot $version
    if (-not (Test-Path $src)) {
        git clone --quiet --depth 1 --branch $tag https://github.com/babbaj/nether-pathfinder $src 2>&1 | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "git clone failed for $tag" }
    }
    Copy-Item $Probe (Join-Path $src 'src/bap_probe.cpp') -Force
    $alias = Join-Path $Root "native/alias/$version.cpp"
    $aliasDst = Join-Path $src 'src/bap_alias.cpp'
    if (Test-Path $alias) { Copy-Item $alias $aliasDst -Force } elseif (Test-Path $aliasDst) { Remove-Item $aliasDst -Force }

    $cmakeLists = Get-Content (Join-Path $src 'CMakeLists.txt') -Raw
    if ($cmakeLists -match 'add_subdirectory\(zlib-ng\)') {
        $zlibCommit = ((git -C $src ls-tree HEAD zlib-ng) -split '\s+')[2]
        $zlibDir = Join-Path $src 'zlib-ng'
        if (-not (Test-Path $zlibDir) -or -not (Get-ChildItem $zlibDir -Force -ErrorAction SilentlyContinue)) {
            if (Test-Path $zlibDir) { Remove-Item -Recurse -Force $zlibDir }
            git clone --quiet https://github.com/zlib-ng/zlib-ng $zlibDir 2>&1 | Out-Null
            git -C $zlibDir checkout --quiet $zlibCommit 2>&1 | Out-Null
            Remove-Item -Recurse -Force (Join-Path $zlibDir '.git')
        }
    }

    foreach ($abi in $Abis.Split(',')) {
        $abi = $abi.Trim()
        if (-not $abi) { continue }
        switch ($abi) {
            'arm64-v8a' { $target = 'aarch64-linux-android21' }
            'x86_64' { $target = 'x86_64-linux-android21' }
            default { throw "unsupported ABI: $abi" }
        }
        $build = Join-Path $BinRoot "npf-$version-$abi"
        if (Test-Path $build) { Remove-Item -Recurse -Force $build }
        Write-Host "==> nether-pathfinder $version / $abi"
        $log = "$build.log"
        & $CMake -G Ninja -S $src -B $build `
            "-DCMAKE_MAKE_PROGRAM=$Ninja" `
            "-DCMAKE_TOOLCHAIN_FILE=$Ndk/build/cmake/android.toolchain.cmake" `
            "-DANDROID_ABI=$abi" `
            '-DANDROID_PLATFORM=android-21' `
            '-DANDROID_STL=c++_static' `
            '-DCMAKE_BUILD_TYPE=Release' `
            "-DPATHFINDER_TARGET=$target" `
            '-DSHARED_LIBRARY=ON' `
            '-DCMAKE_CXX_FLAGS=-DJNI_VERSION_1_8=JNI_VERSION_1_6' `
            '-DCMAKE_SHARED_LINKER_FLAGS=-Wl,-z,max-page-size=16384 -Wl,--gc-sections' *> $log
        if ($LASTEXITCODE -ne 0) { Get-Content $log -Tail 40; throw "cmake configure failed for $version/$abi" }
        & $CMake --build $build --parallel *>> $log
        if ($LASTEXITCODE -ne 0) { Get-Content $log -Tail 60; throw "cmake build failed for $version/$abi" }

        $dest = Join-Path $OutDir "npf-$version/$abi"
        New-Item -ItemType Directory -Force -Path $dest | Out-Null
        $so = Join-Path $dest 'libnether_pathfinder.so'
        Copy-Item (Join-Path $build 'libnether_pathfinder.so') $so -Force
        if (Test-Path $Strip) { & $Strip --strip-unneeded $so }
        Write-Host ("    -> {0} ({1} bytes)" -f $so, (Get-Item $so).Length)
    }
}



