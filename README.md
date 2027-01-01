> [!WARNING]
>
> 声明：这个版本由 [6078HITHEDAY](https://github.com/6078HITHEDAY) 自行维护，基于 [Steaf23/BingoReloaded](https://github.com/Steaf23/BingoReloaded)。新增的辅助功能只来自本仓库。
>
> 这些功能默认关闭。是否开启，以及是否符合所在服务器的规则，由使用者自行决定并承担责任。请勿将这些改动归到上游作者身上。本仓库依照 [GPL-3.0](LICENSE) 按原样提供。

<p align="center">
  <img alt="BingoReloaded Companion" src="BingoReloadedCompanion/mc1.21.11/src/client/resources/assets/bingoreloadedcompanion/icon.png" width="96">
</p>

<h1 align="center">BingoReloaded Companion</h1>

<p align="center">
  Fabric <b>1.21.11</b> 客户端。进服后显示服务器同步的 Bingo 任务卡。<br>
  辅助功能<b>默认全部关闭</b>，只保留任务卡本身。
</p>

<p align="center">
  <a href="https://github.com/6078HITHEDAY/BingoReloaded/releases/latest"><img alt="最新发布" src="https://img.shields.io/github/v/release/6078HITHEDAY/BingoReloaded?label=%E5%8F%91%E5%B8%83&color=3D8B5A"></a>
  <a href="https://github.com/6078HITHEDAY/BingoReloaded/actions/workflows/companion-1.21.11.yml"><img alt="构建状态" src="https://img.shields.io/github/actions/workflow/status/6078HITHEDAY/BingoReloaded/companion-1.21.11.yml?label=%E6%9E%84%E5%BB%BA"></a>
  <img alt="Minecraft 1.21.11" src="https://img.shields.io/badge/Minecraft-1.21.11-5B8C3A">
  <img alt="Fabric Loader 0.18.4 或更高" src="https://img.shields.io/badge/Fabric-0.18.4%2B-C4A35A">
  <img alt="Java 21" src="https://img.shields.io/badge/Java-21-C47B4A">
  <a href="LICENSE"><img alt="GPL-3.0" src="https://img.shields.io/badge/License-GPL--3.0-555555"></a>
</p>

<p align="center">
  <a href="https://github.com/6078HITHEDAY/BingoReloaded/releases/download/v1.6/bingoreloadedcompanion-1.6-mc1.21.11.jar"><img alt="下载 Companion 1.6" src="https://img.shields.io/badge/下载-Companion%201.6-3D8B5A?style=for-the-badge"></a>
</p>

<p align="center">
  <a href="https://github.com/6078HITHEDAY/BingoReloaded/releases/tag/v1.6">1.6 发布说明</a>
  &nbsp;·&nbsp;
  <a href="#装进-12111">安装</a>
  &nbsp;·&nbsp;
  <a href="#按用途打开开关">功能开关</a>
  &nbsp;·&nbsp;
  <a href="#按键">按键</a>
</p>

当前正式包是 `bingoreloadedcompanion-1.6-mc1.21.11.jar`。计算在本地完成，服务器和其他玩家不用安装这个模组。

## 装进 1.21.11

1. 使用 Minecraft Java 版 **1.21.11**、Java 21、Fabric Loader **0.18.4** 或更高版本，并安装适配 1.21.11 的 Fabric API。
2. 把 JAR 放进当前实例的 `mods` 文件夹。已有 Companion 时替换旧版，只留一个。
3. 加入已开启任务卡同步的 BingoReloaded 服务器。同步协议与 Companion 1.4 相同。开局后屏幕上会出现任务卡。

服务器没开同步时，客户端拿不到任务，也不会出现合成提示。

可选模组，都要适配 1.21.11：

| 模组 | 作用 |
| --- | --- |
| Mod Menu | 图形界面里开关功能、调整 HUD |
| JEI 或 REI | 在采集清单里查看配方和用途。装其中一个即可 |

## 按用途打开开关

Mod Menu 里选中 BingoReloadedCompanion，点配置。悬停开关可看说明。点「完成」后立即生效并保留到下次启动。「取消」或 Esc 放弃更改。「全部关闭」之后同样要点「完成」。

| 想做的事 | 打开 |
| --- | --- |
| 看哪些物品现在能做 | 任务格边框。可再开聊天提醒 |
| 看单格还缺什么、怎么做 | 缺失材料、制作步骤 |
| 自选多个目标，合并缺口 | 采集清单、制作步骤 |
| 在背包或箱子里找材料和目标 | 背包高亮、容器高亮。两个可以分开开 |
| 跟着一条推荐路线去收集 | 连线推荐、悬浮清单 |
| 把烧炼时间和燃料算进去 | 熔炼规划。可搭配任务格边框和制作步骤 |
| 从任务卡点进清单 | 采集清单、点击展开任务卡 |
| 完成时让那一格闪一下 | 任务完成高亮 |
| 查配方或用途 | 采集清单，并安装 JEI 或 REI |

没装 Mod Menu 时，先启动一次再退出，把 `config/bingoreloadedcompanion-features.json` 里要开的项改成 `true`，然后重新进入游戏。`bingoreloadedcompanion.json` 只存 HUD 位置和缩放，两边互不影响。

从 1.5 升级后，旧配置可能没有新增的键，缺少的开关默认关闭。要启用「点击展开任务卡」，请在原有 JSON 对象里将 `"planner": true` 和 `"expand": true` 都设好。要启用「任务完成高亮」，请设置 `"glow": true`。缺少的键可以手动添加，用逗号分隔各项，保留其他设置。

「HUD 布局」仍是原来的移动、缩放和显隐。悬浮清单打开后，还要在布局里让这个元素保持可见。

下面的说明都假设对应开关已经打开。

## 边框只标未完成的物品

颜色跟着背包变。进度、统计和其他非物品任务不加这层边框。

<table>
  <tr>
    <td align="center" width="25%"><b>🟩 绿色</b><br>材料齐，可以直接合成<br><sub>8 个木板，可以做箱子</sub></td>
    <td align="center" width="25%"><b>🟧 琥珀色</b><br>先做出中间材料<br><sub>2 个原木，先做成木板</sub></td>
    <td align="center" width="25%"><b>🟦 浅蓝色</b><br>原料和估算燃料已齐，还要烧炼<br><sub>铁桶：3 个粗铁和 1 个煤炭</sub></td>
    <td align="center" width="25%"><b>没有额外边框</b><br>材料不够、不用合成，或没有可用配方<br><sub>箱子任务，只有 1 个原木</sub></td>
  </tr>
</table>

材料刚凑齐、而且不用烧炼时，本地聊天栏会提示可以合成。每个目标单独计算，几个格子可能在用同一批材料。提示不会自动合成、不会消耗物品，也不会发给其他玩家。

开启「任务完成高亮」后，新完成的那一格会短暂亮起绿色描边。

## 按 B 合并多个目标

打开背包或容器，把鼠标移到未完成的物品格上，可以看到这一格还缺什么。悬停也能预览这一个目标的制作步骤。

没有其他界面时按 <kbd>B</kbd> 打开采集清单。背包或容器开着时，<kbd>B</kbd> 不会打开它，改用下面的「点击展开」。左键多选，选中的格子是青色。右侧合并还缺的材料，滚轮翻页，Esc 关闭。快捷键可以在按键设置里改。

不自己选格子时：

- 普通 Bingo 的 3×3 和 5×5 会用金色标出推荐的一行、一列或一条对角线，清单跟着这条线。
- 其他模式计算全部未完成的物品任务。
- 取消最后一个自选格后，回到上面的默认范围。

同时选中铁桶和剪刀、背包里有 3 个铁锭时，清单只显示还缺 2 个铁锭。计算会先留下背包里已经有的目标物，再让多个任务共用剩下的材料和合成余料。任务完成或被换掉后，对应选择会取消。

面板左上角显示完成进度。悬停已完成的任务可以看到完成者。选中任务后，左下角的「清空」按钮会显示已选数量，点击即可取消全部选择。没有选中任务时，这个按钮会隐藏。

点右上角「步骤」查看当前清单的完整制作顺序，再点「清单」回到缺口。只想看某一个物品时，单独选中那一格。

开启「点击展开任务卡」后，鼠标没拿着物品时，左键点 HUD 上的任务格，会关掉当前背包或容器并打开这个面板。

连线按估算成本从低到高排。每个未完成物品任务 1 分，每缺一份材料加 4 分，每合成一次加 1 分，未完成的非物品任务每格 32 分。背包或任务卡一变就重算。不算地形、物品稀有度和队友背包。清单只列物品任务。有多种材料可用时给出一种方案。搜索到上限时，可能直接列出中间产物。

## 金色是目标，青色是材料

| 位置 | 金色 | 青色 |
| --- | --- | --- |
| 背包 | 还没完成的目标物 | 当前清单要的原料、中间材料和燃料 |
| 箱子等容器 | 同上，只作提示 | 同上。拿进背包之后才计入缺口 |

按 <kbd>R</kbd> 隐藏任务卡时，悬浮清单和这些槽位高亮一起隐藏。

悬浮清单最多显示 4 种缺口，并注明还有几种。材料已经齐，或者打开了容器时，它会自己隐藏。位置和大小在 HUD 布局里调。

## 烧炼单独算时间和燃料

做铁桶、背包里有 3 个粗铁时，路径是：

```text
1. 粗铁 ×3 → 铁锭 ×3
   熔炉 30 秒，高炉 15 秒
2. 铁锭 ×3 → 铁桶 ×1
3. 燃料大约还要 1 个煤炭
```

有对应的高炉或烟熏炉配方时，步骤里会同时写出耗时。

燃料按熔炉连续烧炼估算。先留出任务物和配方材料，再统计背包里剩下的煤炭、木炭、煤炭块、熔岩桶、竹子、木棍、干海带块、原木和木板。缺口折算成煤炭，可以用别的燃料代替。中途换炉、停炉或分成几炉，消耗可能更高。不读炉子里已经放进去的燃料，也不检查附近有没有炉子。

## 配方搜索停在这些边界

- 读取本机原版工作台的有序和无序配方。服务器上的自定义配方可能和提示不一致。
- 多步合成会复用剩余材料。为了控制计算量，最多向下找 8 层，复杂配方可能漏报。
- 包含原版熔炉配方，以及对应的高炉、烟熏炉耗时。
- 不算装备烧成粒的回收配方，也不算营火、切石机、锻造台和特殊合成。

在清单里，悬停未完成的物品任务或缺失材料：右键或 <kbd>R</kbd> 看配方，<kbd>U</kbd> 看用途。没装 JEI 或 REI，或者鼠标没放在可查的物品上时，这一步没有结果。

## 按键

| 按键 | 在哪里 | 做什么 |
| --- | --- | --- |
| <kbd>B</kbd> | 没有其他界面时 | 打开采集清单。需要已开启「采集清单」，并且任务卡已经同步 |
| <kbd>R</kbd> | 游戏中 | 隐藏或显示任务卡，连带悬浮清单和槽位高亮 |
| 左键 | 清单里的任务格 | 选中或取消。青色表示已选 |
| 右键或 <kbd>R</kbd> | 清单里，鼠标在物品上 | 用 JEI 或 REI 查看配方 |
| <kbd>U</kbd> | 清单里，鼠标在物品上 | 查看用途 |
| 左键 | 背包或容器已打开，手里没拿物品 | 点 HUD 任务格，关掉当前界面并打开清单。需要「采集清单」和「点击展开任务卡」 |
| Esc | 清单 | 关闭 |

<details>
<summary>从源码构建和发版</summary>

### 自动构建

[GitHub Actions](https://github.com/6078HITHEDAY/BingoReloaded/actions/workflows/companion-1.21.11.yml) 在 PR 和 `main` 推送时跑共享测试与客户端测试，校验并上传 JAR 和测试报告。也可以手动运行。

### 发布下一版

1. 把 `BingoReloadedCompanion/mc1.21.11/gradle.properties` 里的 `mod_version` 改成目标版本，例如 `1.7`。可以在 [`.github/companion-notes`](.github/companion-notes) 放一份 `v1.7.md`，只写「本版变化」的正文。没有这份文件时，自动列出上一版以来最近 30 条非合并提交。
2. 把修改合进 `main`，先看 Actions 摘要里的发布说明预览。确认后给那个提交打标签并推送：

```sh
git fetch origin main
git tag v1.7 origin/main
git push origin v1.7
```

3. 与 `mod_version` 一致的 `v主版本.次版本` 或 `v主版本.次版本.补丁号` 标签会构建、测试，并创建正式 Release，附上 JAR、直链、SHA-256 和构建记录。不用事先建 Release。普通分支、PR 和手动运行不会发布，也不会覆盖已有版本。

### 本地构建

在仓库根目录用 Gradle 9.6 和 JDK 25 执行。编译目标是 Java 21。

```sh
gradle -p BingoReloadedCompanion/mc1.21.11 test remapJar
```

成品在 `BingoReloadedCompanion/mc1.21.11/build/libs/`。保留整个仓库目录。1.21.11 子项目会复用父目录里的材料匹配算法和单元测试。根目录默认项目面向 26.3。

</details>

## 来源与许可

本仓库由 [6078HITHEDAY](https://github.com/6078HITHEDAY) 在 [Steaf23/BingoReloaded](https://github.com/Steaf23/BingoReloaded) 之上独立维护。玩法、指令和服务端配置见 [BingoReloaded Wiki](https://github.com/Steaf23/BingoReloaded/wiki/Overview)。许可证是 [GPL-3.0](LICENSE)。
