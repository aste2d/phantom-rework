# 幻翼重做 · Phantom Rework

[![Download on Modrinth](https://img.shields.io/badge/Download_on-Modrinth-00AF5C?style=for-the-badge&logo=modrinth&logoColor=white)](https://modrinth.com/mod/phantom-rework) [![Join Discord](https://img.shields.io/badge/Join-Discord-5865F2?style=for-the-badge&logo=discord&logoColor=white)](https://discord.gg/EDyrpjbCv4) [![Star on GitHub](https://img.shields.io/badge/Star_on-GitHub-181717?style=for-the-badge&logo=github&logoColor=white)](https://github.com/aste2d/phantom-rework) [![Support on Ko-fi](https://img.shields.io/badge/Support_on-Ko--fi-FF5E5B?style=for-the-badge&logo=ko-fi&logoColor=white)](https://ko-fi.com/aste2d)

![大幻翼抓取玩家](docs/media/cover-hq.webp)

幻翼成为以腐肉为食的中立猎群。熬夜仍会让它们出现，但不会让它们主动攻击玩家。攻击幻翼、干扰捕猎或拿走它们正在吃的腐肉，会激怒整个猎群。大幻翼还会抓起目标投下，或把其他敌对生物搬到目标附近。

**仅需服务端安装，原版客户端即可加入。** 支持 Minecraft Java 26.3 和 26.4（Fabric）。

[观看有声录像](docs/media/cover-hq.mp4)。

[English](README.md) · 简体中文

## 中立猎群

幻翼沿用原版的自然生成条件。同一批生成的幻翼属于同一个猎群，会向附近同群成员共享仇恨。

以下行为会激怒猎群：

- 攻击其中一只幻翼。
- 攻击猎群正在捕猎的生物，无须击杀它。
- 拿走幻翼正在吃的腐肉。

经过猎群、观看捕猎或捡起无人进食的腐肉不会触发仇恨。漏斗收取腐肉也不会激怒幻翼。

默认猎物包括僵尸、溺尸、尸壳、僵尸村民、僵尸猪灵、僵尸马、僵尸疣猪兽、僵尸鹦鹉螺和骆驼尸壳。头部装备和顶棚可以保护猎物，使其不被主动捕猎；主动挑衅后，这些保护不会阻止幻翼反击。

![幻翼进食腐肉](docs/media/feeding.webp)

[观看高清有声录像](docs/media/feeding.mp4)

幻翼接近掉落的腐肉并进食。

## 大幻翼

普通幻翼使用俯冲攻击。大幻翼还可以使用投技和搬运，出招间隔为普通幻翼的两倍。

| 招式 | 行为 |
| --- | --- |
| 俯冲 | 飞向目标，接触时造成伤害。 |
| 投技 | 抓起目标，升到高处后释放，造成坠落伤害。 |
| 搬运 | 寻找会攻击目标的生物，将它搬到目标附近释放。例如，把苦力怕搬到敌对玩家身边。 |

搬运遵循被搬运生物的攻击条件。飞行生物、正在乘坐或载有乘客的生物不能被抓取；坐下的驯服生物也不会被搬运。

![大幻翼搬运苦力怕](docs/media/creeper-transport.webp)

[观看有声录像](docs/media/creeper-transport.mp4)。演示将搬运权重临时设为 100%，苦力怕使用原版模式。

大幻翼的生命值取决于生成时对应玩家未睡觉的天数：基础为 36 点，每完整一天增加 0.5 点。生成后不会随时间继续增长。普通、困难预设自然生成大幻翼的概率分别为 15%、25%；简单和被动生物预设不自然生成大幻翼。

## 应对投技

玩家被幻翼直接攻击命中后开始积累投技进度，盾牌挡住这次攻击也会启动进度。此后，时间和玩家命中幻翼的攻击会增加进度；多只大幻翼共用同一份玩家进度。

进度达到 50 点时，蓝色光环出现，附近的敌对大幻翼会吼叫预警。此后每次大幻翼向可抓取的玩家出招时，投技概率等于当前进度百分比。未抽中时按原权重选择俯冲或搬运。低于 50 点不会发动投技。抓取前仍有 1.5 秒反应时间。

- **举盾：** 正面盾牌可以阻止抓取，并扣减投技进度。
- **躲入遮挡：** 持续位于顶棚下会逐渐提高进度扣减速度；自然增长同时计算，不一定立即下降。
- **脱离战斗：** 附近没有仇恨自己的幻翼时，进度每秒下降 10 点。
- **睡觉或死亡：** 清空投技进度。

投技开始后，进度锁定在触发值，直到释放时清空。被携带者不能用普通近战直接攻击携带自己的幻翼；其他玩家仍可攻击它，荆棘等被动反伤也仍然有效。幻翼死亡会释放乘客，坠落伤害从释放位置重新计算。

![玩家的蓝色投技标记环](docs/media/throw-warning.jpg)

![大幻翼抓取并投下玩家](docs/media/player-throw.webp)

[观看有声录像](docs/media/player-throw.mp4)。演示使用困难预设、25 天未睡觉统计。

### 头盔与坠落保护

大幻翼与普通幻翼使用相同的原版基础攻击力。所有部位按原版计算护甲。佩戴头盔的目标受到幻翼直接攻击或携带碰撞时，护甲结算后的伤害再减半，坠落伤害不变。戴头盔的玩家每次实际受到普通幻翼伤害增加 5 点投技进度，大幻翼增加 10 点。完全格挡只启动计量。

对玩家发动投技时，目标高度等于按难度计算的预计高度乘以出招时的进度百分比。例如预计高度为 19 格，进度为 75% 时，目标高度为 14.25 格。困难预设先按目标最大生命值和摔落减伤调整预计高度。地形、水、缓降等仍会影响实际落地结果。

## 提示与听力无障碍

蓝色光点环不需要开启辅助功能。玩家投技进度达到 50 点后显示，被抓取时隐藏；非玩家生物被锁定为投技目标后即显示。

开启 **Hearing Accessibility** 后，最多显示两条无文字进度条：一条显示自身进度，另一条显示 16 格内其他玩家的最高进度。进度为零时隐藏。

自身光点为深蓝色，其他目标为浅蓝色。进度条默认使用原版蓝色和白色；可选资源包可将它们改为与光点一致的深浅蓝色。



## 设置

通过 `/aste settings` 进入模组目录，或使用 `/aste phantom` 直接打开幻翼设置。普通玩家可切换个人提示，OP 可修改服务器战斗规则。

可调整预设、大幻翼概率、投技高度、进度增长、盾牌格挡、招式权重和搬运范围。每种内置猎物都可以单独开关，也可以通过实体 ID 添加其他模组的生物。玩家与幻翼不能加入主动捕猎列表。

预设包括跟随游戏难度、被动生物、简单、普通和困难，默认跟随游戏难度。被动生物预设下，幻翼仍会活动和进食，但不捕猎、攻击或反击。世界和平难度下不会自然生成幻翼。



<details>
<summary>默认设置与难度差异</summary>

| 设置 | 简单 | 普通 | 困难 |
| --- | --- | --- | --- |
| 自然生成大幻翼的概率 | 0% | 15% | 25% |
| 基础投技高度 | 13 格 | 16 格 | 19 格，按目标摔落承受能力提高 |
| 每次命中幻翼增加进度 | 8 | 12 | 15 |
| 盾牌阻止抓取时扣减进度 | 100 | 50 | 33 |
| 每秒自然增长 | 0 | 1 | 完整未睡觉天数减 3，最低 0、最高 100 |
| 死亡时的未睡觉统计 | 重置 | 减半 | 保留 |

投技进度满值为 100。死亡清空投技进度与处理未睡觉统计是两件事。

所有内置猎物与盾牌阻止抓取默认开启。蝙蝠掉落幻翼皮膜默认关闭，自定义猎物列表默认为空。切换预设会重新载入对应参数；跟随游戏难度时，世界难度变化也会载入对应参数。

</details>

<details>
<summary>安装与兼容性</summary>

Minecraft Java 26.3 请使用 **0.1.0-alpha.14+26.3**，26.4 请使用 **0.1.0-alpha.14+26.4**。

需要 Java **25** 和 Fabric Loader **0.20.1 或更新的兼容版本**。将对应模组 JAR 放入服务器或单人 Fabric 实例的 `mods` 目录。必要的 Fabric API 模块已内置，无须另装完整 Fabric API。多人服务器的客户端无需安装本模组，也不需要资源包才能使用其机制。

可选的 [蓝色进度条资源包](resourcepacks/phantom-blue-bars-26.3.zip) 放入客户端 `resourcepacks` 目录后启用。它会替换原版蓝色和白色进度条贴图，因此其他模组使用这两种颜色的进度条也会受到影响。光点颜色不依赖资源包。

与 Killer Queen Creeper 共存时，可从共享的模组目录进入设置；听力无障碍沿用同一份玩家偏好。

</details>

<details>
<summary>技术细节与当前限制</summary>

设置菜单修改立即生效，并保存到 `config/phantom-rework.json`。手动编辑配置文件需要重启服务器。

抓取使用原版乘坐同步，被抓取者呈现乘坐姿态，没有自定义悬挂动画。搬运会检查生物已有攻击目标和原版目标选择器条件，但尚未覆盖所有 Brain AI 攻击关系。复杂地形、大量玩家，以及其他模组的生物和护甲仍需进一步验证。

OP 可使用 `/aste phantom set <key> <value>` 修改参数，使用 `/aste phantom targets add <实体ID>` 和 `/aste phantom targets remove <实体ID>` 管理自定义猎物。调试入口为 `/aste phantom debug`，提供生成测试幻翼、修改未睡觉天数和投技进度等功能。

OP 可在调试菜单选择“立即投技”，或使用 `/aste phantom debug throw <高度> [目标]`。高度为 1–128 格。选择自己在 64 格内生成的最近空闲调试大幻翼。默认在它能看见的 32 格范围内优先抓取自己生成的调试僵尸，然后选择最近的可抓取生物。指定玩家名或 `@s` 可测试玩家。玩家临时显示“指定高度 ÷ 满进度预计高度”的进度条，最高 100%。锁定期间显示脚下光环，保留吼叫、1.5 秒预警、盾挡和真实摔落伤害。

源码使用 `./gradlew build` 构建，输出位于 `build/libs/`。集成测试使用 `./gradlew smokeJar` 单独构建，只能在独立测试实例运行；测试会修改世界并在结束后关闭服务器。不要将测试 JAR 或 `-sources.jar` 安装到正式服务器。

</details>

## License

**All Rights Reserved**

**You are free to:**

- Include Phantom Rework in **any modpack**.
- Share the official [Modrinth page](https://modrinth.com/mod/phantom-rework).
- Modify the code for **personal use**.

**Without permission, you may not:**

- Redistribute the project or its files separately from a modpack.
- Reuse the code or assets in another public project.

See [LICENSE](LICENSE) for the full terms.
