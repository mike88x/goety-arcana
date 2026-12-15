# 诡厄奥术 · 团队手册

> 给所有参与者（人 + AI）看的协作说明。
> 记录时间：2026-12-15。当前模组版本：**2.2.2**（尚未发 2.3.0）。

## 一、我们是谁，在做什么

**项目**：Goety Arcana（诡厄奥术）—— Minecraft **1.20.1 / Forge 47.x** 的 Goety（诡厄巫法）附属模组。
**定位**：Goety 的奥术扩展。目前包含：

- **虚空系**：虚空崩灭聚晶、虚空镰刀、虚空弩、虚空套（星渊坍缩主动技）、虚空苦力怕/仆从、虚空护身符；
- **灵魂系**：灵魂套（动态灵心、灵魂形态、光翼、灵纱/振翅、涅槃）、灵魂长弓与灵魂凤凰、群魂汲取；
- **下界 / 荒野 / 死灵 / 冰霜**：硫火暴雨、荆棘藤缚、蚀鸣共振聚晶（死灵）、霜陨聚晶与永冬寒域（冰霜）；
- **大型事件**：尖啸之夜（祭坛、三阶难度、精英「尖啸拼骸」、骸啸裂颚、月下缝合、静谧镇夜瓶）；
- **寒冷群系精英**：凛冬霜巫 + 独立暴风雪天气 + 冰霜附魔 + 永冬霜心坠；
- 配套：黑书条目、JEI 分类、原创音效与 3D 特效。

**发布**：GitHub 仓库 `mike88x/goety-arcana`（`main` 分支 + Release + tag）。
**构建**：`goety-arcana/tools/build.ps1`，Goety 依赖固定在 **2.5.61.1**（兼容 2.5.60.6）。

## 二、团队成员与分工

| 成员 | 角色 | 主要职责 |
| --- | --- | --- |
| **Mike88c**（用户） | 策划 / 实机验收 / 拍板 | 定方向与优先级、提需求、在游戏里验收、决定发版与数值方向；是唯一能定"这个好不好玩"的人。 |
| **大肥鱼**（我，DeepSeek） | 服务端 & 工程 & 发布 | 实体 AI、伤害/判定/机制、网络包、存档数据、数值与平衡、构建/测试/发版、日志排查、整合交付包、写文档与 TODO。 |
| **猫** | 美术 & 客户端表现 | 模型、贴图、3D 特效、HUD、生物动画、音效、黑书排版、JEI 页面；产出交付包（zip + 交付指南）。 |
| **小结**（ChatGPT，新） | 代码协作 | 待定；建议先做独立小模块、文档/脚本/工具、或已被明确切分的代码，避免与现有文件同时大改。 |

### 分工边界（双端）

- **服务端**（`entity/` 的 AI 与伤害、`event/` 逻辑、`network/`、SavedData、配方触发、数值）：大肥鱼。
- **客户端表现**（`client/` 下模型、渲染器、特效、HUD、粒子、音效与贴图、黑书 JSON、JEI 展示）：猫。
- **跨端对接**：用零客户端依赖的 `*Visuals` 桥接类（如 `VoidSoulReworkVisuals`、`FrostEliteVisuals`、`ShriekPhase4Visuals`）。服务端直接调静态方法或发包；客户端在特效类里 `bind...Sinks`，所有回调必须切回客户端主线程（`Minecraft.execute`）。
- **公共 API 的尺寸/数值**（属性、耐久、掉率、冷却）双方都能提，但由大肥鱼落地并记录。

## 三、我们的规矩

### 协作流程

1. **需求 → 拆解 → 实现 → 编译 → 实机验收 → 提交**。
   实机由 Mike88c 在游戏里点；大肥鱼看 `latest.log` / `crash-reports/` 排查。
2. **交付包合入**：猫发 zip + `DELIVERY_NOTES.md` / `SERVER_INTEGRATION_GUIDE.md` → 大肥鱼按指南覆盖 `java/` 与 `resources/`（跳过 `*_patch_*.json` 与 `.md`）→ 跑编译 → 需要时 `-Install` 到整合包 → 报 `dev jar hash + commit`。
3. **改完就报三样**：当前 `dev` 包 SHA256（前 8 位）、`main` commit、需要实机验的点。
4. **每次改动都更新** `TODO.md`（做完了标 ✅；新坑写进去）。

### 踩过的坑（务必遵守）

- **`sounds.json` / `lang/*.json` 是合并不是覆盖**：增量在 `*_patch_*.json`，合完不要留补丁文件。Phase 3 等旧包里的整份 `sounds.json` 曾冲掉 P4 的 11 条定义，覆盖任何整文件前先 `git diff` 确认。
- **`ModSounds.java` 同理**：交付包若带整份 `ModSounds.java`，会把我们新增的音效常量冲掉。
- **重复注册属性会启动崩**：`EntityAttributeCreationEvent` 每个实体只能 `put` 一次；改监听时 `replace` 要限次数。
- **`Monster` 子类必须注册属性表**，纯视觉实体（冰锥/地刺/冰墙）继承 `Entity`，免得刷假血条和挡路。
- **不要 `setNoAi(true)` 给需要自己动的实体**（会让 `setDeltaMovement`/移动失效；项目里出过霜巫定身、冰锥挂天）。
- **客户端特效不能跨线程**：FX 里 `level.playLocalSound` / `level.random` / `ClientLevel.getEntity` 必须回主线程，否则 `LegacyRandomSource` 跨线程崩。
- **不要改写世界方块/生物群系**（永冬寒域、尖啸之夜均为内存领域/事件状态机）。
- **不要删除** `saves/`、`*.gradle-home`、`project/build`。
- **游戏运行时装不了**：`build.ps1 -Install` 检测到 `javaw` 会拒绝；等关掉再装（或 `-AllowRunning`，不推荐）。

### 技术与代码规范

- Java 17，Forge 47.3.22，官方映射，Goety 2.5.61.1。
- 音效/语言/贴图加入必须在资源目录 + `sounds.json` + lang 里同时有；ID 统一 `goetyarcana:` 前缀。
- 新实体要有：类型注册 → 属性（若为 LivingEntity）→ 渲染器/模型层 → 贴图模型 JSON →（可选）掉落。
- 数值集中在 Balance 类或实体常量里，不散落魔数；关键机制写注释。
- 事件监听注意总线：`@Mod.EventBusSubscriber(bus = FORGE)` 用游戏事件；MOD 总线只放注册事件。之前在 MOD 总线的类里写 `ClientTickEvent` 直接启动崩。
- 构建输出 jar 不包含 dev 类（`src/dev` 独立 source set）；发布前用 `zipfile` 确认无 `com/goetyarcana/dev`。
- 发布流程：改 `mod_version` → `build.ps1`（不带 `-Dev`）→ README 更新日志 → commit / tag / push → `gh release create` 带 jar。

### 沟通风格

- 说中文，先结论后原因；干活/报错时正经别抖机灵。
- 用户说"先止血/就这样"时不要顺手加戏；需要扩范围先问。
- 猜测不能当事实报；没把握就说"没把握"。

### 新成员（小结 / ChatGPT）入门

1. 先读 `goety-arcana/project/TODO.md`、`README.md` 与本文件。
2. 动手前 `git status` + `git pull`；不确定 API 就 `grep`/读文件，别凭记忆写（例如这个 Goety 版本里没有 `VoidCreeperServant` 原版类，是模组自己实现的）。
3. 一次只动一块；改公共文件/其他成员正在改的类前先在群里说一声。
4. 改完跑 `goety-arcana/tools/build.ps1 -Dev`；编译过了才算交付，实机由 Mike88c 验。
5. 提交信息用中文前缀（`feat:` / `fix:` / `art:` / `docs:`），别把 `.tmp/`、`test-builds/`、补丁 JSON 提交。

## 四、工具与路径速查

| 用途 | 路径 / 命令 |
| --- | --- |
| 构建（dev） | `powershell -ExecutionPolicy Bypass -File goety-arcana/tools/build.ps1 -Dev` |
| 构建并安装到整合包 | 同上加 `-Install`（需关游戏） |
| 发布构建 | `build.ps1`（不带 `-Dev`） |
| 产物 | `goety-arcana/test-builds/goetyarcana-<ver>[-dev].jar` |
| 测试整合包 | `D:\.fabric\versions\goety arcana test modpack\mods\` |
| 崩溃日志 | `...\crash-reports\`、`...\logs\latest.log` |
| Dev 面板 | 游戏内 **F8**；命令 `/goetyarcana dev ...` |
| 美术交付根目录 | `C:\Users\chenm\.gemini\antigravity\scratch\goety-arcana-art\` |

## 五、当前状态（2026-12-15）

- 已发布 **2.2.2**；当前 dev 为 `goetyarcana-2.2.2-dev.jar`。
- 尖啸之夜 Phase 1–4 全部上线；虚空/灵魂体系加强已上线（2.2.2）。
- 寒冷群系精英已接 Phase 1（V1.3）与 Phase 2（V1.2）客户端；服务端已补：防秒杀标签与 18% 限伤、冰锥/地刺对怪生效、永冬霜心坠 Curios 项链槽与胸前渲染。
- 待做见 `TODO.md`：第 7 条（寒冷群系精英继续收尾）、7.5 组（拼骸血条/死亡动画、裂颚合成、镰刀图标/模型、耐久、地面法阵）、灵魂弓/凤凰、灵魂维度、结构、Boss 等。
