<div align="center">

<img src="docs/images/logo-badge.svg" height="140" alt="nx2Arm">

<h1>nx2Arm</h1>

**你的 Switch 游戏，原生跑在安卓与 ARM Linux 上。**

不是模拟器。移植、构建、运行都在设备上完成，不需要电脑。

[![Stars](https://img.shields.io/github/stars/zFitness/nx2Arm?style=social)](https://github.com/zFitness/nx2Arm/stargazers)
[![Forks](https://img.shields.io/github/forks/zFitness/nx2Arm?style=social)](https://github.com/zFitness/nx2Arm/network/members)
[![Issues](https://img.shields.io/github/issues/zFitness/nx2Arm?style=flat)](https://github.com/zFitness/nx2Arm/issues)
[![License](https://img.shields.io/github/license/zFitness/nx2Arm?style=flat&label=license)](LICENSE)

[![中文](https://img.shields.io/badge/🇨🇳_中文-current-green)](README.zh.md)
[![English](https://img.shields.io/badge/🇺🇸_English-available-blue)](README.md)

| 🎮 **游戏数量** | 📱 **安卓 + ARM Linux** | 🤖 **内置 Agent** | 📚 **移植案例与文档** |
|:---:|:---:|:---:|:---:|
| **<!-- count:ported -->90 / 201<!-- /count -->**<br><!-- count:playable -->69<!-- /count --> 可玩 · <!-- count:experimental -->13<!-- /count --> 实验 · <!-- count:wip -->5<!-- /count --> 进行中 · <!-- count:boots -->3<!-- /count --> 能启动 | 手机 APK 与 ARM64 Linux 启动器（AppImage）<br>同一套移植流水线，设备自己构建 | 跑在设备自己的 Linux 环境里<br>离线案例知识库，自己读日志排错 | [移植指南](docs/PORTING_GUIDE.md) · [完整清单](docs/PORT_CHECKLIST.md)<br>[快速开始](docs/GETTING_STARTED.md) |

</div>

## 四块屏幕上跑同一份游戏

### 安卓手机

| App 界面 | 游戏运行 |
|:---:|:---:|
| <img src="docs/images/app-screens.png" width="100%" alt="安卓 App：构建页、助手、游戏内菜单与设置页"> | <img src="docs/images/zelda-echoes-of-wisdom-rp6.png" width="100%" alt="在安卓设备上运行的《塞尔达传说：智慧的再现》，60 FPS"> |

### DroidDeck（ARM64 平板）

<img src="docs/images/platforms/droiddeck.svg" width="100%" alt="DroidDeck 占位示意图：左为启动器库页，右为设备上运行的游戏">

*左：启动器库页；右：设备上原生运行的游戏。示意图为占位图，待替换成真机截图。*

### Droidspaces（Ubuntu 26.04 容器）

<img src="docs/images/platforms/droidspaces.svg" width="100%" alt="Droidspaces 占位示意图：左为 Ubuntu 26.04 桌面会话与启动器，右为容器中运行的游戏">

*左：Ubuntu 26.04 桌面会话里的启动器与构建命令；右：容器里原生运行的游戏。示意图为占位图，待替换成真机截图。*

### Armada OS（SteamOS 风格的 ARM64 掌机系统）

<img src="docs/images/platforms/armadaos.svg" width="100%" alt="Armada OS 占位示意图：左为启动器库页，右为 Steam 游戏库">

*左：启动器库页；右：Steam 库。示意图为占位图，待替换成真机截图。*

---

#### 🆕 最新亮点

- **改名 nx2Arm**：项目的新名字，定位是「安卓 + ARM Linux，设备端原生移植与运行」。
- **设备端自移植**：选一个游戏文件，点开始移植，后台跑完进库即玩；glibc rootfs 让工具在设备上原生执行，不用 proot，不需要 root。
- **游戏内菜单**：☰ 或返回键打开宿主绘制的菜单，虚拟手柄、画面选项、状态计数与样式，四个页签；帧生成这一版已移除。
- **导出游戏为 APK**：数据包连同宿主打包成可独立安装的游戏，装完不再需要本 App。
- **ARM Linux 线**：同一个宿主构建成 Linux ELF，启动器（AppImage）一键运行数据包；已在 Droidspaces 容器真机跑通两款游戏。

---

## nx2Arm 是什么

nx2Arm 把你自己的 Switch 游戏搬到 ARM 设备上运行：游戏自己的 arm64 代码在设备上原生执行，Switch 的系统服务由宿主程序顶替，NVN 图形调用重放到 Vulkan 上。**它不是模拟器**——你提供游戏文件和密钥，设备在几分钟到几十分钟内把它构建成能直接运行的数据包。

两个门面跑同一套移植流水线：

- **安卓手机上的 App**（APK）：移植、游戏库、运行、助手都在手机里完成，全程没有电脑。
- **ARM64 Linux 上的启动器**（一个 AppImage）：库页运行数据包，构建页在设备上跑同一条流水线，还能加桌面条目与 Steam 条目。

项目的根基是上游的 [nx2android](https://github.com/shirai91/nx2android)（在电脑上移植打包的工具）与 [seedds/nxnative](https://github.com/seedds/nxnative)（宿主、NVN→Vulkan 回放与着色器翻译的引擎）。**自带游戏文件和密钥；本仓库不含任何游戏内容与密钥。**

## 运行要求

### 安卓

- **安卓 8.0（API 26）以上**。
- **空闲空间 1.5 GB 起**：APK 约 272 MB，首次启动的环境约 700 MB，再加上你自己的游戏文件和数据包。
- **GPU 要能读 BC 压缩纹理**：App 只在**高通 Adreno**（骁龙）上开发和测试 —— 实测设备是联想拯救者 Y700（骁龙 8 Elite，Adreno 830）。Xclipse（Exynos 2200 及以后）按理也能读 BC 纹理，但没有实测。
- **其它 GPU（天玑 Mali/Immortalis、PowerVR）**：没有实测。它们读不了 BC 纹理，运行时改用 CPU 解码 —— 更慢，也更占内存。跑通了告诉我们是什么设备。

### ARM Linux

- **一台完整的 ARM64 Linux 机器**（例如 DroidDeck 平板上的 Droidspaces 容器），不是 APK 里那套 rootfs。
- 系统要有 **glibc、python3、桌面会话（X11/Wayland）** 和 **Vulkan 驱动**（游戏要，启动器不要）。界面依赖以 [launcher/README.md](launcher/README.md)、[packaging/arm-linux/README.md](packaging/arm-linux/README.md) 为准：薄包只带代码，厚包（`--with-toolchain`）带 Qt 轮子、clang 工具链与 .NET runtime。
- 没有 FUSE 的机器用 `APPIMAGE_EXTRACT_AND_RUN=1 ./nx2Arm-arm64.AppImage` 解包运行。
- 玩家流程不依赖 ADB 或 root；ADB 只是开发/测试通道。档案走 release 的档案包导入，或直接用带档案的厚包。

### 共同的

- **自己的游戏文件和 `prod.keys`**，都从你自己的 Switch 导出。工具不会替你下载，本项目也不提供获取密钥的方法或链接。

## 安装

### 安卓

1. **下载 App**：从 [Releases](https://github.com/zFitness/nx2Arm/releases/latest) 下载 APK，用系统自带的安装器安装（首次安装要允许未知来源）。
2. **走一遍引导**：存储访问 → 环境 → 密钥 → 完成。环境（rootfs、编译工具和 .NET runtime，约 700 MB）只解压一次，之后更新 App 只带新的小工具。
3. **开始用**：构建页发起移植，游戏库页运行游戏。跳过的步骤随时能在设置里补，库里的入口会提醒缺什么。

### ARM Linux

1. **下载启动器**：从 [Releases](https://github.com/zFitness/nx2Arm/releases/latest) 拿 ARM64 的 AppImage，加上执行权限直接启动；`./nx2Arm-arm64.AppImage --check` 可以在不开窗口的情况下检查这台机器。
2. **导入档案包**：设置页导入 release 的 `nx2a-profiles-r<版本>-<commit>.zip`，和手机 App 的导入方式一样。
3. **构建与运行**：Build 页选游戏文件开始构建，Library 页点 **Run** 运行数据包。包自带宿主二进制、模块与 `env.txt`，运行不需要 AppImage 本身。

这条线目前是手工分发的测试交付，**不走发布 tag**；APK 仍是本 fork 唯一的发布物。

## 移植游戏

### 在设备上移植（推荐）

- **安卓**：构建页点 **选择游戏文件**，选本体（旁边的更新和 DLC 会一起带上），再点 **开始移植**。移植在后台跑，通知栏里能看到进度；跑完数据包直接出现在游戏库里。
- **ARM Linux**：Build 页选游戏文件，卡片会读出它装了什么、能不能移植；阶段和耗时逐条出现，日志在下面，失败或取消都不留残留。

移植选项：**Touch game**（屏幕手柄一开始隐藏）、**60 fps**、**Experimental port**（还没适配的游戏）。

### 在电脑上移植

PC 端工具由上游 nx2android 发布；本仓库的发布页只放设备端产物。

1. 从上游 [nx2android Releases](https://github.com/shirai91/nx2android/releases/latest) 下载对应平台的压缩包（Windows / macOS ARM / Linux x64 / Linux ARM64），解压后启动 **nx2android**。
2. **Setup** 页：点 **Download missing tools**（Android NDK、.NET SDK 和 platform-tools，约 1 GB），设置你的 **prod.keys**，每一行都会变绿。
3. **Port** 页：选择放着 NSP、XCI、NSZ 或 XCZ 文件的文件夹（本体、更新、DLC），点 **Port**。
4. 数据包留在游戏文件夹里；手机 App 读的是自己私有目录里的那份，想在手机上玩就在手机上移植。其实完全不需要电脑。

### 常见开关

- **触屏玩的游戏**：勾 **Touch game**（电脑端 `--touch`）。屏幕手柄一开始隐藏，除了菜单按钮以外的触摸都交给游戏；暂停菜单里可以再把手柄叫出来。
- **热闹场景里被绘制调用拖慢的游戏**：电脑端勾 **Multithread replay**（`--mt-replay`），游戏的 Vulkan 命令改到单独的线程上记录，下次不带这个选项重新移植之前一直生效。
- **想摆弄屏幕按键**：暂停菜单的 **Gamepad** 页签 → **Edit layout**，拖动移动、双指或 **− / +** 缩放；**Save** 保留，**Cancel** 丢弃，**Snap to grid** 默认关且会记住。
- **日志里出现 "AllocateAddressRegion … refused (0x1803)"**：把 **Extra address space**（`--alias-headroom`）调到 16 GB，再不行 24 GB；[packaging/INSTALL.md](packaging/INSTALL.md#when-something-goes-wrong) 说得更细。
- **着色器在 Oodle 压缩包里**（《阿尔宙斯》《Z-A》）：设备上移植时本机就解了；桌面工具移植时这一步在连着的设备上跑，请备好 platform-tools（adb）并打开 USB 调试。
- **中文或韩文显示成 `???`**（电脑端）：把含这些字符的 TrueType 字体设为 **System font**（`--shared-font`，单个 `.ttf`，不是 `.ttc`）；`devtools/make_shared_font.py` 可以把你手上的字体合成一个。
- **游戏要读主机系统数据**：电脑端把系统文件（`.nca`）拷到文件夹，用 `--firmware <文件夹>` 指定；不给的话宿主用空的替身（安卓自带字体、生成的图标）。

## 玩游戏

**从游戏库启动。** 安卓上游戏是 App 里的一个页面：那里写着是哪个游戏、文件在哪、用什么语言和哪个 Vulkan 驱动来跑，主按钮就是开始游戏；退出游戏回到库，最近任务里只有一条。ARM Linux 上从 Library 页点 **Run**，数据包自带运行环境，一步就进游戏。

**游戏语言**按游戏自己选，选择写进数据包的 `env.txt`，一直有效。设备自带驱动排在 Vulkan 驱动列表第一个，换驱动也在游戏详情里选。

### 游戏内菜单

☰ 按钮（或返回键）打开宿主绘制在游戏画面上的菜单，四个页签：

- **Gamepad**：虚拟手柄是否绘制、不透明度、布局编辑器（拖动、双指缩放、网格吸附）、摇杆触摸区、震动、音频输出，以及手柄面键按位置（Switch）还是按标签（Xbox）传给游戏。
- **Game**：帧率计数器、SGSR 1.0 放大与锐度、掌机 / 底座模式、存档管理。
- **Counter**：计数器要显示哪些行（帧率、SoC、电量、驱动）和帧时间曲线。
- **Style**：计数器放哪、什么颜色、什么描边、多大。

这一版里没有帧生成，也没有多人手柄映射和手柄中心（一个手柄一个玩家）。

### Vulkan 驱动

驱动是玩家的，不是数据包的：设置页的 **Vulkan 驱动** 分区可以下载（Mesa Turnip 构建，从它们自己的地址）、从文件导入、删除。Adreno 8xx 那个 Turnip 构建内置在 App 里，启动时自动展开到私有目录并标记为内置，不归玩家删。电脑端则在 Port 页设 **Vulkan driver folder**（`--vulkan-driver-dir`），数据包把驱动带上，由玩家选。

### 存档

**设备上**：游戏库页 → 游戏 → 详情页 → **存档**。**导出存档**让系统文件管理器选地方，把存档打成 zip；**导入存档…** 从任意来源收包。导入会替换当前存档，所以 App 先问一遍并自动备份（目录名以 `-before-import` 结尾）；包名里带着别的游戏 ID 的包会被拒绝，解开后的大小有上限。卸载 App 会连存档一起删掉，先拷出来。

**电脑上**（桌面工具的 **Saves** 页签）：用 adb 在设备和电脑之间搬运存档，导出的文件与主机存档工具的格式一致，主机的存档也能同样导入。

### 导出游戏为 APK

1. 游戏详情菜单 → **Export this game as an APK**。确认框说明数据文件夹和 APK 放在你选的目录（默认 `/storage/emulated/0/NX2A-Games/`）、数据多大、那个文件夹就是导出游戏的家（别移动、别删除）、APK 要你自己装，以及 App 会把数据也拷进导出游戏自己的目录。
2. 导出会复制数据、把宿主做成独立的 NativeActivity，再打包 APK；大游戏复制要几分钟。
3. 用系统文件管理器点 `.apk` 安装。装完的游戏能启动、不要权限，也不再需要本 App。

拷贝数据走 App 自己的 ADB 通道（和它关掉安卓子进程限制用的是同一条），需要打开无线调试并配对一次；拷不成就留在你选的目录里，App 会告诉你手动拷进哪个目录。每个导出的游戏都用 App 自己的密钥签名，同一个游戏再导出可以覆盖安装；但**重装本 App 会换掉密钥**，得先把旧的导出游戏卸掉。

## 游戏

移植器知道 **<!-- count:ported -->90 / 201<!-- /count -->** 款游戏（<!-- count:playable -->69<!-- /count --> 可玩 · <!-- count:experimental -->13<!-- /count --> 实验 · <!-- count:wip -->5<!-- /count --> 进行中 · <!-- count:boots -->3<!-- /count --> 能启动）。这里不逐款罗列：每款游戏的状态、版本、实测设备与署名都在 [docs/PORT_CHECKLIST.md](docs/PORT_CHECKLIST.md)，上游能在安卓上跑的清单见 [nx2android 的 Games](https://github.com/shirai91/nx2android#games)。

## 内置 AI 助手

App 自带一个助手，跑在设备自己的 Linux 环境里 —— 就是移植工具跑的那个环境。它自己去读游戏日志、构建输出和游戏库的状态，用 App 当前的语言回答；随 App 一起装好，你只需要给它一个模型（设置页填厂商、模型和 key，key 留在你自己的设备上）。问它游戏为什么闪退、移植为什么构建不出来、游戏库里都有什么，它自己去看，不用你截图。

### 多 Agent

助手是一个主会话，下面挂着子代理。出问题的游戏交给「案例工」—— 它负责那一局的案例档案：症状、原因、打算怎么修、改了哪些文件。探索型的子代理只读不写；代码改动要等玩家确认方案之后才动手。它加载的技能随 App 一起发：

![助手是怎么搭起来的：App 通过 JSONL 与环境里长驻的 pi 进程对话，环境经由 App 内置代理连到玩家自己的模型 API，知识库被加载进 agent](docs/images/agent-architecture.png)

| 技能 | 干什么 |
|---|---|
| `port-failures` | 上游的 PR 读了一遍，整理成一份诊断 |
| `inspect-game` | 读游戏自己的文件，看它是什么 |
| `card-unpack` | 移植包里带的游戏卡 |
| `environment-check` | 设备上的环境准备好了没有 |
| `cheats`、`cheat-crash` | 游戏吃不吃金手指，以及吃了会不会崩 |

### 带出来的知识

`port-failures` 最值得一说：**400 多个上游 PR**，整理成一份离线诊断 —— 构建卡在哪一步、着色器分割为什么只找到这么点、崩溃、黑屏、花屏、卡住。每个案例都带着「是什么证据认出了它」和「该由哪一层来修」（引擎里的通用规则，还是某个游戏自己的档案）。设备的网络常常根本连不上 GitHub，所以知识放在设备上。bring up 一个游戏从读崩溃日志到写出修复，本来是一个人、一款游戏、一个晚上；现在这些案例写下来了、能搜了，每台装了 App 的设备上都有。

### 助手修好的游戏

| 游戏 | 修了什么 | 证据 | 状态 |
|---|---|---|---|
| 忍者小龟（Teenage Mutant Ninja Turtles: Shredder's Revenge，`0100BB8017F24000`） | 游戏开局就调 Epic 的在线 SDK，而宿主一律拒绝 SDK 模块，它解了个空指针就崩了；现在档案点头，SDK 就照常加载 | [案例分支](https://github.com/zFitness/nx2Arm/tree/case/0100BB8017F24000-tmnt) | 能玩；已毕业进正式适配列表 |
| 空之轨迹 2 代（Trails in the Sky 2nd Chapter，韩版，`0100E8B028B54000`） | 纹理构建器没有回答「这块存储是谁的」，色调映射读到一片零，`fmod(colour, 0)` 出来 NaN，整个场景全黑 | [案例分支](https://github.com/zFitness/nx2Arm/tree/case/0100E8B028B54000-sky2nd) | 画面不再全黑；已毕业进正式适配列表 |
| 荒野大镖客（Red Dead Redemption，`01007820196A6000`） | 着色器藏在 Rockstar 加密的 RPF6 归档里，分割工具读不了（0 个）；电影又另开一个音频渲染器，宿主不驱动它，片头之后画面一直黑 | [案例分支](https://github.com/zFitness/nx2Arm/tree/case/01007820196A6000-rdr) | 着色器分割过了，3,628 个；标题画面回来了 |

其中两个已经「毕业」：档案与修复都进了主线，因此算进本页顶部的数字里（表里留着这一行，是为了说明是谁修好的）。荒野大镖客还在案例分支上。你的游戏也一样？游戏详情页 → 助手 → **贡献上游**，把案例档案打成 zip，挂到[案例档案 issue](https://github.com/zFitness/nx2Arm/issues/new?template=case_file.yml)上。

## 限制

- **只跑有档案的游戏**：列表之外的游戏需要先做 bring-up；起点是上游的 [调查手册](nxnative/docs/agents/README.md)（提取、测绘、攻关、图形、调试）。
- **安卓的 GPU 兼容面**：开发和测试都在高通 Adreno 上；其它 GPU 只能走 CPU 解码 BC 纹理，更慢也更占内存。
- **ARM Linux 还年轻**：宿主已在 Droidspaces 容器真机跑通 Mario vs. Donkey Kong 和 13 Sentinels: Aegis Rim（均 60 fps），**不能推及全游戏兼容**；其它游戏、手柄虚拟按键与 ImGui 菜单收尾都未验证。AppImage 目前是手工分发供测试，不走发布 tag。
- **自带文件**：仓库、App 和任何发布包里都没有游戏数据、固件或密钥，也不替你下载或查找。

## 为开发者

从零开始看：[docs/GETTING_STARTED.md](docs/GETTING_STARTED.md) —— 要装哪些工具、两个开发循环（桌面工具和手机 App）、测试怎么跑、发布怎么走。从仓库跑起来、命令行、仓库结构、打包、测试和提交信息规范：[docs/DEVELOPMENT_GUIDE.md](docs/DEVELOPMENT_GUIDE.md)；它是怎么搭起来的：[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。ARM Linux 线的入口是 [launcher/README.md](launcher/README.md)、[launcher/SPEC.md](launcher/SPEC.md) 与 [packaging/arm-linux/README.md](packaging/arm-linux/README.md)。

APK 的构建是 `bash packaging/android-apk/build_apk.sh`（加 `release` 出发布包），ARM Linux 的 AppImage 用 `packaging/arm-linux/build_appimage.py`。提交信息走 Conventional Commits，由 `.githooks/commit-msg` 校验。

## 参与贡献

欢迎贡献，第一个贡献不必是代码。

- **某个游戏在你设备上能跑了？** 提一个 **Game report** issue：游戏、设备、版本和帧率；它会把游戏写进清单，并署上你的名字。
- **某个游戏还跑不起来？** 提一个 **Port request** issue；有些游戏根本没法移植，issue 会写明是哪些，下一个人不用再白忙一晚。
- **想移植一个游戏？** [docs/PORTING_GUIDE.md](docs/PORTING_GUIDE.md) —— 完整流程，在设备上或电脑上都能做，而且全程其实用不上电脑。
- **想改代码、文档或做翻译？** [CONTRIBUTING.md](CONTRIBUTING.md) —— 规则、仓库结构、测试和提交信息规范。

没有合适模板的问题也欢迎：开一个 issue，打上 `question` 标签即可。

## 致谢

这条分支站在别人的地基上：

- **[nx2android](https://github.com/shirai91/nx2android)** —— 本仓库基于的项目：PC 端把游戏移植打包成 APK；它的维护者与贡献者是助手知识库的来源，几百个 PR 蒸馏成随 App 一起发的诊断。
- **[seedds/nxnative](https://github.com/seedds/nxnative)** —— 底下的引擎：顶替主机系统服务的宿主、NVN→Vulkan 回放、着色器翻译器，以及众多移植参照的档案。上游 MIT；本 fork（`nxnative/`）与本仓库其余部分一样 GPL-3.0-or-later。
- **nxnative 的各位贡献者** —— 引擎、工具链和档案都是他们写的。
- **两个上游的维护者们** —— 审陌生人递来的 PR，也给像这条分支一样的来路留一扇门。
- **[NX2Apple](https://github.com/LNPANDY/NX2Apple)** —— 同一条引擎的苹果路线：macOS 构建器和 iPhone/iPad 共享的游戏库；README 风格也参考了它。
- **[BananaNative](https://github.com/Raphix91/BananaNative)** —— 把引擎带到安卓、让几款 Switch 2 游戏在手机上原生跑起来的分支。
- **[Mesa](https://www.mesa3d.org/)** —— Turnip，可下载的 Adreno Vulkan 驱动。
- **[Armada](https://armadaos.dev/)** —— SteamOS 风格的 ARM 掌机系统，让同一套数据包活在游戏模式与 Steam 库里。
- **所有提 issue、投补丁、写档案、翻译文档的人** —— 这条分支也站在他们的工作上。

## 法律

### 密钥与游戏文件

移植需要你自己的 `prod.keys` —— 你的主机自己用的密钥。本仓库及其发布包里没有密钥、游戏文件、固件或任何从游戏里提取出来的东西，工具也从不下载这些，本项目不提供获取密钥的方法或链接。两者都从你自己的 Switch 导出，不要把它们或做出来的数据包分享出去。

本工具用于运行你自己拥有之游戏的个人备份。你如何获取游戏文件与密钥、在你所在的地方这样做是否合法，由你自行判断并承担。

### 商标

Switch、NVN 以及这份 README 里出现的游戏名称，是任天堂和各自发行商与开发者的商标；这里只用它们来标明本工具兼容哪些游戏，以及解释技术细节。本项目与它们没有任何关联，也未得到它们的认可或赞助。

### 免责

软件按 [LICENSE](LICENSE) 中的许可「按原样」提供，不作任何明示或暗示的担保；使用风险由你承担。

## 贡献者

这个仓库历史里的每一个人，以及以后带着 PR 来的人：移植一个游戏、修一个设备上的 bug、改一处文档，都算。一份"某个游戏在我这儿能跑"的报告也算。

<!-- ALL-CONTRIBUTORS-LIST:START - Do not remove or modify this section -->
<!-- prettier-ignore-start -->
<!-- markdownlint-disable -->
<table>
  <tbody>
    <tr>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/shirai91"><img src="https://avatars.githubusercontent.com/u/8848513?v=4&size=100" width="100px" height="100px" alt="Tung Pham"/><br /><sub><b>Tung Pham</b></sub></a><br /><a href="https://github.com/zFitness/nx2androidX/commits?author=shirai91" title="Code">💻</a> <a href="https://github.com/zFitness/nx2androidX/commits?author=shirai91" title="Documentation">📖</a> <a href="https://github.com/zFitness/nx2androidX/commits?author=shirai91" title="Tests">⚠️</a> <a href="https://github.com/zFitness/nx2androidX/pulls?q=is%3Apr+reviewed-by%3Ashirai91" title="Reviewed Pull Requests">👀</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/zFitness"><img src="https://avatars.githubusercontent.com/u/41500499?v=4&size=100" width="100px" height="100px" alt="zfitness"/><br /><sub><b>zfitness</b></sub></a><br /><a href="https://github.com/zFitness/nx2androidX/commits?author=zFitness" title="Code">💻</a> <a href="https://github.com/zFitness/nx2androidX/commits?author=zFitness" title="Documentation">📖</a> <a href="https://github.com/zFitness/nx2androidX/commits?author=zFitness" title="Tests">⚠️</a> <a href="https://github.com/zFitness/nx2androidX/pulls?q=is%3Apr+reviewed-by%3AzFitness" title="Reviewed Pull Requests">👀</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/15622162922"><img src="https://avatars.githubusercontent.com/u/49612681?v=4&size=100" width="100px" height="100px" alt="15622162922"/><br /><sub><b>15622162922</b></sub></a><br /><a href="https://github.com/zFitness/nx2androidX/commits?author=15622162922" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/mijuu"><img src="https://avatars.githubusercontent.com/u/3092175?v=4&size=100" width="100px" height="100px" alt="Raymond"/><br /><sub><b>Raymond</b></sub></a><br /><a href="https://github.com/zFitness/nx2androidX/commits?author=mijuu" title="Code">💻</a> <a href="https://github.com/zFitness/nx2androidX/commits?author=mijuu" title="Tests">⚠️</a></td>
    </tr>
  </tbody>
</table>

<!-- markdownlint-restore -->
<!-- prettier-ignore-end -->

<!-- ALL-CONTRIBUTORS-LIST:END -->

## 许可

本仓库自己拥有并维护的代码 —— 移植器、桌面工具、手机 App、打包、文档，以及本 fork 维护的 nxnative 引擎树 —— 是 GPL-3.0-or-later：[LICENSE](LICENSE)。[NOTICE.md](NOTICE.md) 说明这些条款覆盖什么、各项的版权归谁、以及本仓库延续了哪些上游代码。树里的第三方代码保留各自的许可，每个组件都列在 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

手机 App 的这一构建不含帧生成；它用到的第三方组件都是宽松许可的，每一项的许可文本都在 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 里。这对 App 意味着什么，见 [android/NOTICE.md](android/NOTICE.md)。
