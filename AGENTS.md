# nx2androidX — Agent 指南

> 本仓库对 AI agent 的权威上下文；`CLAUDE.md` 只指向这里。
> **主产物是 Android 手机 app（APK）；ARM Linux 是并行的第二条线。**
> 本文只负责分工、边界和路由。操作细节按需读取对应 Skill，不要预加载整份平台历史。

## 0. 先按任务分工，别选错机器

| 任务 | 默认环境与位置 |
|---|---|
| Android app、APK、通用核心与代码审查 | **Mac 主 checkout**，`/Users/zhengmiao/mygitworks/nx2android` |
| ARM Linux 启动器、Linux host、容器移植、AppImage、Linux 真机验证 | **平板的 Droidspaces 容器**，直接在容器里编辑、构建、测试，不从 Mac 反复同步源码 |
| DroidDeck 桌面 / Steam 大屏 / 用户侧运行验证 | 平板上的 **DroidDeck 会话树**；它不是 Droidspaces 容器 |
| 上游 Apple/iOS 材料 | 只作引擎参考，不是本产品方向 |

- Droidspaces 容器：`ubuntu26`，完整 ARM64 Ubuntu；容器内 checkout 当前为 `~/work/nx2androidX`。
- DroidDeck 会话树：用户点击的桌面与 Steam 环境；有独立 uid、SELinux 与数据路径。
- Mac 不再承担 Linux 的“改一点 → 传平板 → 再验证”日常循环；ADB 只用于仍需宿主导出证据或操作界面的场景。
- 两线的 library/work 不自动互通，绝对路径不能照搬。

### 任务一进来，先加载 owning Skill

| 要做的事 | 先看 |
|---|---|
| 加游戏档案、改共享核心 | `.claude/skills/nx2android-dev/SKILL.md` |
| Android 真机排障、帧率与实况验证 | `.claude/skills/switch-android-port/SKILL.md` |
| Droidspaces 容器开发、构建、文件桥 | `.claude/skills/droidspaces/SKILL.md` |
| DroidDeck GUI 部署 / GUI 移植走查 | `.claude/skills/nx2a-tablet-gui/SKILL.md`、`.claude/skills/nx2a-tablet-port/SKILL.md` |
| DroidDeck 平台坑、双 uid、AppImage 启动链 | `.claude/skills/droiddeck-debug/SKILL.md` |
| **构建、验证、交付 ARM64 AppImage** | **`.claude/skills/nx2android-appimage/SKILL.md`** |
| 发版 | `.claude/skills/nx2android-release/SKILL.md` |
| 推上游 / 同步上游 | `nx2android-upstream-pr` / `nx2android-upstream-sync` 对应 Skill |

## 1. 项目身份与目录

血统：`shirai91/nx2android` 桌面移植工具 → 本 fork 把移植与运行搬进 Android app；引擎来自 `seedds/nxnative`（Apple 路线），fork 在 `nxnative/`。不存在“PC 版 nx2androidX”路线图。

| 位置 | 本 fork 的职责 |
|---|---|
| `android/` | Gradle + Kotlin 手机 app，产品本体 |
| `nxnative/dm/android/` | Android Vulkan/Horizon/输入/覆盖层，产品本体 |
| `nxnative/dm/games/<title ID>/` | 游戏档案；Android 关键是 `android.tsv` |
| `porter/` | 共用移植流水线 |
| `phone_tools/` | 随 payload 进手机的小工具 |
| `gui/` | 玩家桌面壳，不是开发重心 |
| `launcher/` | ARM Linux 图形启动器（PySide6/Qt），调用 `porter.phone_cli`，不复制流水线 |
| `nxnative/dm/linux/` | ARM Linux SDL3/Vulkan 前端，与 Android 共享宿主核心 |
| `nxnative/dm/menu/` | 自有共享暂停菜单；Android 迁移状态看对应 openspec change |
| `packaging/` | 桌面玩家包、`android-apk/` APK、`arm-linux/` AppImage |
| `nxnative/dm/ios/` 及其余上游材料 | 上游遗产，本 fork 不动 |

## 2. 常用构建与验证入口

### Mac：Android

```sh
bash packaging/android-apk/build_apk.sh [debug|release]  # APK；payload 下载缓存不入库
python -m porter tools --download                        # 缺工具链时，约 1 GB
```

- 宿主/着色器改动重编：`nxnative/dm/android/build.py`。
- 设备在 `devtools/device.json`；adb 优先 `tools/platform-tools/adb`，存在时也可用 `~/Library/Android/sdk/platform-tools/adb`。
- CI `.github/workflows/android-apk.yml` 只由 tag 或手动触发；推分支不构建。
- 不要把 `packaging/build_bundle.py`（玩家桌面 zip）当本 fork 的 Android 打包/发布。

### 平板 Droidspaces：ARM Linux

容器内直接开发，优先 `git pull --ff-only` 获取已推送状态；本地修改、分支和提交留在容器，Mac 只继续 Android 工作。命令细节、FUSE 桥与执行位坑看 `droidspaces` Skill。

```sh
# 容器内的常用入口
cd ~/work/nx2androidX
python3 -m unittest discover tests                  # 提交门禁按 owning Skill；日常先跑相关用例
```

Mac 侧仍需驱动容器时，先解析 adb 序列号，再经 `droidspaces ... run -- /bin/bash -c '<整段>'`；不要把管道和分号直接交给 Android shell。

### 平板 Droidspaces：AppImage

**不要在 Mac 上构建 ARM64 AppImage。** PyInstaller bootloader、wheel 与 ELF 都是 aarch64 原生，不能交叉构建。先读 `nx2android-appimage` Skill，那里包含依赖、薄/厚包、真实 FUSE 验证、桌面交付和 uid/SELinux 规则。

```sh
cd ~/work/nx2androidX
# 厚包；薄分发包去掉 --with-profiles
.venv/bin/python packaging/arm-linux/build_appimage_frozen.py \
  --with-profiles --payload dist/nx2android --python .venv/bin/python
```

- 旧链 `build_appimage.py` 与冻结链 `build_appimage_frozen.py` 的边界以 `packaging/arm-linux/README.md` 和 Skill 为准，不自行宣布“所有机器自包含”。
- AppImage 是当前测试交付，**不发版 tag**；APK 仍是唯一正式发布物。
- Linux 游戏运行依赖系统 loader/libc/SDL3/Vulkan；编译 sysroot 绝不进游戏的全局 `LD_LIBRARY_PATH`。
- RomFS 所在 work 是持久运行资源，不是可弃缓存；失败重建必须保留旧 pack、引用资源、save 与 settings。

## 3. 发布：规则与操作分开

发版的逐步命令、检查清单和事故案例全在 `nx2android-release` Skill。以下是必须始终知道的规则：

- 基版本在 `porter/__init__.py`；tag 为 `v<base>-alphaNN` 或 `v<base>`；app `versionName` 在 `android/app/build.gradle.kts`，与去 `v` 的 tag 一致。
- **只有 tag 触发构建**。重推 tag 才重建；产物来自 tag 的提交。`gh release create ... --verify-tag --prerelease` 不带 zip。
- 每个 `gh` 命令带 `--repo zFitness/nx2androidX`；`.claude/hooks/release_guard.py` 会拦截违规 release 操作。
- 预发布用 GitHub pre-release。让 alpha 成为当前版本不仅需要去 pre-release 标记，还可能需要显式 `make_latest=true`；操作后必须实查，不凭记忆。
- 把 release 退回草稿再发布时，草稿与发布两步都显式保留 `--prerelease=true`，否则会让正式版玩家收到 alpha。
- 发布附件是 APK 与游戏档案包；桌面 workflow 只在需要时手动触发，AppImage 不进入这条发布线。
- notes 双语，并含 `Community ports`；名单由 `devtools/release_contributors.py` 和档案署名生成。
- 发布只检查本次新增/修复的游戏；旧游戏新问题留给后续补丁。
- QQ 公告是可选、逐群容错且不决定发版成败；网盘由 release 或维护者手动触发，推 tag 本身不发网盘。具体实现看 workflow 与 `devtools/netdisk/`。

## 4. 硬约束

- **游戏文件和调试产物只放主 checkout 的 `.gamedump/<App>/`**；NSP/NSZ/XCI 用硬链接，不复制。worktree 的 `.gamedump` 同样处理，不在会话临时目录移植。
- 删除 dump 前确认每个文件有至少 2 个硬链接；唯一副本先问用户。会话结束前说明仍残留的 `.gamedump` 或超过 1 GB 的目录及原因。
- `prod.keys` 与游戏文件不进仓库、不进聊天；只打印 key 名。
- `tools/`（NDK、.NET、platform-tools、prod.keys）只在主 checkout。**绝不在 worktree 给 `tools/` 建任何链接**；删 worktree 前逐个删链接本身（不带 `-r`），再删 worktree。
- 分支合并后清理 worktree，并用 `git branch -d` 删除已合并分支。
- 核心改动优先通用规则；游戏差异进 profile，不在核心里堆游戏分支。
- 手机/平板上的引擎复制件不是版本库。改动必须落回本仓库分支；子代理在设备上的修复至少保留 diff 到该 case 的 `gamespec/<title ID>/files/`。
- 移植类改动必须有真机实况、截图或帧率证据；编译成功不等于真机通过。
- 提交只在被要求时做，使用 checkout 自己的 git 身份；Conventional Commits，由 `.githooks/commit-msg` 校验。
- 不覆盖、不回退、不顺手提交其他会话或用户的未提交工作；先读 `git status` 和 diff。

## 5. 工具与 token 纪律

- 开始时只读本文与 owning Skill；不要预载所有 Skill、发布日志或 `my-docs/`。
- 未知结构先派 explore Agent 定位；主 Agent 不重复它做过的全仓搜索。需要改动时由 owning Agent 负责，不让只读探索 Agent 写文件。
- 用 glob/grep 定向查找，再 read 相关段落；不以全仓 cat、完整 progress log 或大型 diff 代替定位。
- 日常先跑覆盖改动的测试；提交前按 owning Skill 跑要求的完整门禁，不把“全量测试”当作每次小改的默认动作。
- 构建前先读现有脚本和参数，不新写一条平行打包链；真机部署后记录实际构建标识和证据。
- 需要历史根因时才读 `my-docs/`，并保留当时环境；指南以 Skill、SPEC 和 packaging 文档为准。
- 回复用清楚路径列出改动、测试和未验证项，避免把推测写成事实。

## 6. 语言

- 对外产物一律英文：README、docs、代码注释、日志、报错、提交信息、脚本输出。
- 尚未实现或明显不对的日志以 `[RED] ` 开头。
- 匹配游戏自带非 ASCII 文本时写转义，不写字符本身。
- 需求与任务记录用中文。

## 7. 文档索引

| 内容 | 单一来源 |
|---|---|
| 分层与目录契约 | `docs/ARCHITECTURE.md` |
| 仓库运行、测试、提交 | `docs/DEVELOPMENT_GUIDE.md` |
| 游戏进度 | `docs/PORT_CHECKLIST.md`、`docs/PORT_STATUS.md` |
| 上游档案与档案包 | `docs/UPSTREAM_PROFILES.md`、`porter/profiles_layer.py`、`devtools/profiles_zip.py` |
| ARM Linux 玩家用法与形态 | `launcher/README.md`、`launcher/SPEC.md` |
| AppImage 基线与链路边界 | `packaging/arm-linux/README.md` + `nx2android-appimage` Skill |
| 历史调查（含 armlinux 专栏） | `my-docs/`，不是默认指南 |
| 上游 Apple 引擎材料 | `nxnative/AGENTS.md`、`nxnative/docs/agents/` |

## 8. 防漂移约定

- 改功能同时更新其契约文档：动 `launcher/`、`nxnative/dm/linux|menu/`、`packaging/arm-linux/`，同轮更新 `launcher/SPEC.md`、`packaging/arm-linux/README.md`、`docs/ARCHITECTURE.md` 的对应段落。
- 验收标准写进 `openspec/changes/<change>/tasks.md`，不写进 AGENTS。
- AGENTS 只记稳定结论；菜单进度、刚打出的包、当前 Latest 等瞬态放 change/tasks 或实查来源。
- 同一事实只在一份文档展开，其余位置用一句话加链接，不复制第二份。
- “已支持/已验证”必须给实现位置或构建/测试记录；代码存在、编译成功、真机通过是三种不同证据。
- 易变数字用自动生成或明确实查：游戏数由 `python3 docs/gen_tables.py` 生成；版本与 release 状态以代码和 `gh release view` 为准。
