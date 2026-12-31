# BingoReloaded Companion · Fabric 1.21.11

这是 [6078HITHEDAY](https://github.com/6078HITHEDAY/BingoReloaded/tree/fabric-1.21.11) 自用的客户端改版，基于 [Steaf23/BingoReloaded](https://github.com/Steaf23/BingoReloaded)。这个分支独立维护，没有向上游合并的计划。

## 任务卡合成提示

客户端会根据背包里的材料，给尚未完成的物品任务加上彩色边框。以任务「获得一个箱子」为例，边框会随背包内容变化。

| 任务格 | 含义 | 背包示例 |
| --- | --- | --- |
| 🟩 绿色 | 材料齐全，可以直接合成 | 8 个木板 |
| 🟧 琥珀色 | 先合成中间材料，再做目标物品 | 2 个原木，先做成 8 个木板 |
| 原样显示 | 材料不足、无需合成或没有可用配方 | 仅有 1 个原木 |

刚凑齐材料的目标会出现在本地聊天栏。每个目标单独计算，多个高亮格可能需要同一批材料。提示不会自动合成、消耗物品或向其他玩家发送消息。

## 安装

1. 使用 Minecraft Java 版 **1.21.11**、Java 21、Fabric Loader 0.18.4 或更高版本，并安装适配 1.21.11 的 Fabric API。
2. 把 `bingoreloadedcompanion-1.4-mc1.21.11-crafting.jar` 放进当前游戏实例的 `mods` 文件夹。已有 Companion 时请替换旧版，只保留一个版本。
3. 加入支持 Companion 1.4 任务卡同步的 BingoReloaded 服务器，开始对局后查看屏幕上的任务卡。服务器无需安装本改版，其他玩家也无需更换客户端。

这个版本沿用[上游 1.21.11 分支](https://github.com/Steaf23/BingoReloaded/tree/1.21.11)的客户端协议。服务器未启用任务卡同步时，本地提醒无法获取任务目标。

## 支持范围

- 读取本地原版背包和工作台的有序、无序配方。服务器自定义配方可能与提示不同。
- 支持多步合成和剩余材料复用。为控制计算开销，最多向下查找 8 层，复杂配方可能漏报。
- 暂不计算熔炼、切石、锻造和特殊合成配方。

## 从源码构建

在仓库根目录使用 Gradle 9.6 和 JDK 25 执行以下命令。编译目标为 Java 21。

```sh
gradle -p BingoReloadedCompanion/mc1.21.11 test remapJar
```

成品位于 `BingoReloadedCompanion/mc1.21.11/build/libs/`。请保留整个仓库目录结构，1.21.11 子项目会复用父目录中的材料匹配算法和单元测试。根目录默认项目面向 26.3。

## 原项目与许可

感谢 Steaf23 和原项目贡献者。玩法、指令与服务端配置请参阅[原版 Wiki](https://github.com/Steaf23/BingoReloaded/wiki/Overview)。本分支沿用 [GPL-3.0 许可证](LICENSE)。
