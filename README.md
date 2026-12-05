# Baritone Android Patch

给 **Baritone 内置的 nether-pathfinder** 打补丁，让 Android 上的 Java 版 Minecraft（FCL、PojavLauncher、PojavLauncher-based 启动器）也能使用 Baritone 的**鞘翅飞行 / 下界飞行**。

> 新版 Baritone 不再把 `nether-pathfinder` 当成外部依赖模组，而是**把它的代码和原生库一起打进 Baritone 自己的 jar 里**（实测 v1.17.0 / v1.18.0 / v1.20.0 的 `META-INF/jars/nether-pathfinder-1.6.jar`，类名 `dev.babbaj.pathfinder.NetherPathfinder`）。26.x 分支的最新代码把它重写成了纯 Java，类名也改成 `baritone.process.elytra.pathfinder.NetherPathfinder`。这两种形态本 mod 都能识别。库内只提供 **glibc**（Linux）、macOS、Windows 的二进制。Android 用的是 **Bionic** libc，`System.load()` 必然失败，于是 Baritone 关闭整个 elytra（鞘翅）路径查找——表现就是“飞行功能用不了”。这个 mod 会在运行时替换成用 Android NDK 交叉编译的同版本原生库。

## 功能

- **一个 jar 通吃**：不引用任何 Minecraft / Fabric API 类，因此不挑 Minecraft 版本，也不挑 Fabric Loader 版本（≥ 0.14）。
- **自动识别 Baritone 版本**：通过反射比对 nether-pathfinder 类的原生方法签名，自动选择 1.0 / 1.1 / 1.2 / 1.3.0 / 1.4.1 / 1.5 / 1.6 对应的原生库。
- **同时兼容新旧类名**：`dev.babbaj.pathfinder.NetherPathfinder`（沿用多年）和 `baritone.process.elytra.pathfinder.NetherPathfinder`（新构建改名后的名字）都有 hook；`.so` 里也同时导出了这两套 JNI 符号（新名字通过转发实现）。纯 Java 实现则自动跳过。
- **兼容 Meteor**：Meteor Client 内置的 Baritone 使用同一个类名，同样生效。
- **零配置**：装上就有用，不需要改启动参数；桌面端完全无副作用（自动走原版逻辑）。
- **可诊断**：日志写入 `logs/baritone-android-patch.log`，同时打印到启动器日志。

## 支持情况

| Baritone 版本 | Minecraft | nether-pathfinder | 状态 |
| --- | --- | --- | --- |
| v1.17.0 | 1.21.11 | 1.6 | ✅ 重点支持 |
| v1.16.0 | 1.21.9 – 1.21.10 | 1.6 | ✅ |
| v1.13.1 – v1.15.0 | 1.21.4 – 1.21.8 | 1.4.1 | ✅ |
| v1.11.x – v1.12.0 | 1.21 – 1.21.3 | 1.6 | ✅ |
| v1.9.6 – v1.10.8 | 1.19.4 – 1.20.6 | 1.6 | ✅ |
| 更早的第三方构建 | — | 1.0 – 1.5 | ✅（按签名自动匹配） |
| Meteor Client 各版本内置 Baritone | 对应 MC | 同上 | ✅ |
| v1.18.0 – v1.20.0（26.x 正式版） | 26.1 – 26.3 | 1.6（实测内置） | ✅ |
| 26.x 分支最新代码 | 26.x | 类名改为 `baritone.process.elytra.pathfinder.NetherPathfinder`（当前为纯 Java） | ✅ 纯 Java 自动跳过；若是 native，已导出新类名的 JNI 符号 |

ABI：**arm64-v8a**（绝大多数手机）与 **x86_64**（模拟器 / Chromebook）。
上游 `nether-pathfinder` 有 `static_assert(sizeof(jlong) == sizeof(void*))`，**32 位 ARM（armeabi-v7a）无法支持**。

## 安装

1. 安装 Fabric Loader + Fabric API（Baritone 本身的要求）。
2. 把 `baritone-android-patch-1.1.0.jar` 和 Baritone 一起放进 `mods/`。
3. 启动游戏。首次进入世界后检查 `logs/baritone-android-patch.log`：

```
[Thu Dec 05 ...] platform=Linux/aarch64 java=21.0.x -> loaded nether-pathfinder 1.6 for arm64-v8a
```

看到 `loaded` 就说明原生库已加载并通过 JNI 自检。之后用 `#elytra` / Baritone 的飞行功能即可。

### 如果没生效

日志里会写明原因，常见情况：

| 日志 | 含义 / 处理 |
| --- | --- |
| `no bundled native for nether-pathfinder X / arm64-v8a` | 你的 Baritone 用了未收录的 nether-pathfinder 版本，请带日志提 issue |
| 加载失败后 `falling back` | 例如 glibc 桌面 Linux；会自动使用 Baritone 自带的库 |
| `not Linux/64-bit, using Baritone bundled <os>` | Windows / macOS / 32 位，正常现象，走 Baritone 原有逻辑 |
| `falling back to Baritone's own loader` | 本 mod 已放弃接管，Baritone 行为与未安装时一致 |

### 平台判断（和 nether-pathfinder 自己一致）

只按 `os.name` + `os.arch` 判断，和上游 `getNativeLibName()` 的思路完全一样：

| os.name | os.arch | 处理 |
| --- | --- | --- |
| 含 `linux` | `aarch64` / `arm64` | 用 `arm64-v8a` 的 Android 库 |
| 含 `linux` | `x86_64` / `amd64` | 用 `x86_64` 的 Android 库 |
| 其它（Windows、macOS、32 位） | — | 不接管，直接 `return false` |

Android 的 JVM 报的就是 `Linux` + `aarch64`，所以 Linux 是唯一需要替换二进制的平台；Windows / macOS 维持原样。
如果 Linux 上加载失败（比如 glibc 桌面发行版），会自动回退到 Baritone 自带的加载器，游戏照常运行。
## 工作原理

1. Mixin 注入 `dev.babbaj.pathfinder.NetherPathfinder.tryLoadLibrary()` 的头部（`@Pseudo`，Baritone 不存在时静默跳过）。
2. 在 Android 上：
   - 反射读取该类所有 `native` 方法的签名，判定 nether-pathfinder API 版本；
   - 从本 mod 的 `assets/baritone_android_patch/natives/npf-<版本>/<ABI>/libnether_pathfinder.so` 取出对应二进制；
   - 按内容 SHA-256 缓存解压到可写目录，`System.load()`；
   - 调用随库一起编译的 `NativeProbe.probe()` 自检 JNI 符号，成功后取消原版方法（省掉 4 MiB xz 解压）。
3. 非 Android 或任何一步失败 → 返回 `false`，完全保留 Baritone 原有逻辑，不会崩游戏。

原生库用 Android NDK r27c 交叉编译，`ANDROID_PLATFORM=android-21`，静态链接 libc++，`-Wl,-z,max-page-size=16384`（兼容 Android 15 的 16 KiB 页设备）。

## 构建

需要 JDK 17+（编译目标是 Java 8）。

```bash
./gradlew build          # 产出 build/libs/baritone-android-patch-<version>.jar
```

原生库已随仓库提供（`src/main/resources/assets/baritone_android_patch/natives/`）。要重新交叉编译（需要 Android NDK r26+、CMake ≥ 3.16、Ninja）：

```bash
export ANDROID_NDK_HOME=/path/to/android-ndk-r27c
./gradlew natives
```

Windows：

```powershell
.\scripts\build-natives.ps1 -Ndk C:\path\to\android-ndk-r27c `
    -CMake C:\path\to\cmake.exe -Ninja C:\path\to\ninja.exe
```

脚本会从 `https://github.com/babbaj/nether-pathfinder` 拉取对应 tag（以及 zlib-ng 依赖），为每个版本编译 `arm64-v8a` / `x86_64`，并把结果写进 `src/main/resources/.../natives/`。

## CI

`.github/workflows/build.yml`：

- `natives`：Ubuntu + NDK r27c，编译全部 nether-pathfinder 版本与 ABI；
- `jar`：下载原生库产物，`./gradlew build`，上传 jar；
- 推送 `v*` tag 时自动创建 Release 并附带 jar。

## 已验证 / 未验证

- ✅ 原生库 ELF 校验：ELF64 AArch64、`LOAD Align 0x4000`、仅依赖 `libc/libm/libdl`、全部 JNI 符号导出。
- ✅ API 指纹识别在 nether-pathfinder 1.0 / 1.1 / 1.2 / 1.3.0 / 1.4.1 / 1.5 / 1.6 的官方 jar 上全部匹配。
- ✅ 注入点 `tryLoadLibrary()` 在 1.0 – 1.6 全部存在（`private static void`）。
- ⚠️ 无真机/模拟器环境，未做 Android 实机回归。欢迎按上面的日志格式反馈。

## 许可与致谢

- 本仓库代码：LGPL-3.0。
- [Baritone](https://github.com/cabaletta/baritone)（LGPL-3.0）与 [nether-pathfinder](https://github.com/babbaj/nether-pathfinder)（作者 babbaj）为其原始作者所有；本仓库只提供 Android 平台的原生编译产物与加载补丁。
- 原生库源码来自 nether-pathfinder 对应 tag，编译时额外加入了一个仅用于自检的 `bap_probe.cpp`。
