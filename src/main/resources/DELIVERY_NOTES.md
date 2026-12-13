# 尖啸之夜 Phase 4 交付说明（月下缝合 + 死灵蚀鸣共振聚晶 + 黑书终章）

本交付包包含 **Goety Arcana（诡厄奥术）Phase 4** 全部美术贴图、原创音效、黑书（Patchouli）中英文条目、Goety 死灵仪式配方及纯原生 3D 特效双端代码，严格遵守零第三方库、零 Mixin、全自定义 RenderType 显式声明 `COLOR_WRITE + LEQUAL_DEPTH_TEST + LIGHTNING_TRANSPARENCY`、回调切回客户端渲染主线程、严格成对 `pushPose/popPose` 红线。

---

## 一、交付文件清单

### 1. Java 客户端与双端桥接（2 份）
| 文件 | 用途 |
| :--- | :--- |
| `java/com/goetyarcana/event/ShriekPhase4Visuals.java` | 双端零耦合桥接类（0 客户端类引用）：月下缝合 `triggerAltarMoonForge`、穿墙音波 `triggerResonantWave`、蚀鸣印记 `syncEchoMark`、二次回声连锁 `triggerEchoChain` |
| `java/com/goetyarcana/client/fx/ShriekPhase4FX.java` | 纯原生 3D 特效渲染器（全部回调自动 `mc.execute` 切回主线程 + 登出自动清场） |

### 2. 资源文件（贴图 / 音效 / 模型 / 配方 / 语言 / 黑书，共 16 份）
| 文件 | 说明 |
| :--- | :--- |
| `resources/assets/goetyarcana/textures/item/resonant_shriek_focus.png` | **32×32** 死灵派系专属外框「蚀鸣共振聚晶」（苍白枯骨爪环 + 暗银镶边 + 4 魂火铆钉 + 裂月双螺旋回声符文） |
| `resources/assets/goetyarcana/models/item/resonant_shriek_focus.json` | 物品模型 |
| `resources/assets/goetyarcana/sounds/resonant_shriek_cast.ogg` | 穿墙尖啸音爆发射原创音效 |
| `resources/assets/goetyarcana/sounds/resonant_shriek_chain.ogg` | 二次回声连锁爆裂原创音效 |
| `resources/assets/goetyarcana/sounds_phase4_patch.json` | 音效注册增量 JSON（合并进 `sounds.json`） |
| `resources/assets/goetyarcana/lang/lang_patch_zh_cn.json` / `lang_patch_en_us.json` | 中英文语言词条增量 |
| `resources/data/goetyarcana/recipes/resonant_shriek_focus.json` | Goety 死灵祭坛仪式配方（`craftType: "necroturgy"`, `soulCost: 8`） |
| `resources/assets/goety/patchouli_books/black_book/{zh_cn,en_us}/entries/goetyarcana/*.json` | 8 篇中英文黑书条目（`shriek_night` 含 5×5×4 祭坛多方块图解、`shriek_amalgam`、`shriekmaw`、`resonant_shriek_focus` 含死灵仪式阵） |

---

## 二、给大肥鱼的服务端落地工单（4 项）

### 1. 拼骸前期防劝退安全阀（`ShriekPhase3Handler` + `ShriekAmalgamEntity`）
- 在 `ShriekPhase3Handler.onServerTick` 生成拼骸前判断：`if (ShriekNightManager.getDifficultyTier(level) <= 1) return;`（**Ⅰ 阶铁甲期绝不自然刷拼骸**）。
- 将刷新偏移从 `±10` 格放宽为 **极坐标 `18 ~ 28` 格**，并同步调整为 **Ⅱ 阶温和版**（血量 `216 HP`、伤害倍率 `0.78×`；Ⅲ 阶维持 `288 HP` 完全体）。

### 2. 方案 B「尖啸祭坛 · 月下缝合铸造『骸啸裂颚』」（`ShriekAltarBlock` + `shriekmaw.json`）
- **移除原工作台无序配方** `data/goetyarcana/recipes/shriekmaw.json`。
- 在 `ShriekAltarBlock.use(...)` 中（且在回响碎片开启尖啸之夜前优先判断）：
  - 当玩家手持 `ModItems.AMALGAM_HEART.get()` 右键完整成型的悲鸣石碑时：
    1. 若当前不是尖啸之夜（`!ShriekNightManager.isActive(server)`），提示 `message.goetyarcana.shriek_altar.forge_need_night`；
    2. 检查石碑是否已有正在进行的锻造倒计时，若有则提示 `message.goetyarcana.shriek_altar.forge_busy`；
    3. 检查玩家背包或石碑周围 `3.5` 格地面物品栏内是否齐备：`WRAITH_VOCAL_SAC`、`LANTERN_SOUL_RIBS`、`STALKER_VOID_MAW` 各 1 件；若不足则提示 `message.goetyarcana.shriek_altar.forge_need_organs`；
    4. 扣除上述 4 件材料，提示 `message.goetyarcana.shriek_altar.forge_start`，记录 `80 tick`（4 秒）服务端倒计时并广播调用：
       `ShriekPhase4Visuals.triggerAltarMoonForge(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, ShriekPhase4Visuals.DEFAULT_MOON_FORGE_TICKS);`
    5. 倒计时结束时在 `(pos.getX() + 0.5D, pos.getY() + 2.2D, pos.getZ() + 0.5D)` 弹出成品 `ItemEntity(ModItems.SHRIEKMAW.get())`，并播报 `forge_done`。

### 3. 死灵派系「蚀鸣共振聚晶」（`ResonantShriekFocus` + `ResonantShriekSpell` + `ModSounds`）
- **注册项**：
  - `ModSounds` 新增：`RESONANT_SHRIEK_CAST`（`"resonant_shriek_cast"`）与 `RESONANT_SHRIEK_CHAIN`（`"resonant_shriek_chain"`）；
  - `ModItems` 新增：`RESONANT_SHRIEK_FOCUS = register("resonant_shriek_focus", ResonantShriekFocus::new)`。
- **法术核心逻辑（`ResonantShriekSpell extends Spell`）**：
  - `getSpellType()` 返回 **`SpellType.NECROMANCY`**（死灵派系）；
  - 灵魂消耗：基础 `28`，**尖啸之夜激活时减半（`14`）**；`castDuration = 0`（或极短瞬发）、冷却 `22 ticks`；
  - 判定加成：`boolean necroStaff = this.typeStaff(staff, SpellType.NECROMANCY);`、`boolean shriekNight = caster.level() instanceof ServerLevel sl && ShriekNightManager.isActive(sl);`
  - **穿墙音爆锥波**：射程 `double range = necroStaff ? 18.0D : 14.0D;`（尖啸之夜额外 `+2.0D`），沿视线锥体（`dot >= 0.86D`、忽略方块遮挡）对范围内存活且非友方目标造成魔法伤害（基础 `7.5F`，死灵杖 `9.5F`），同时广播：
    `ShriekPhase4Visuals.triggerResonantWave(caster.getId(), eye.x, eye.y - 0.15D, eye.z, dir.x, dir.y, dir.z, range, necroStaff || shriekNight);`
  - **「蚀鸣印记」与二次回声连锁**：
    - 用实体持久数据（如 `PersistentData` 存过期 GameTime 或专设标记 Map）记录目标 5 秒（`100 ticks`）蚀鸣印记，同时挂 `GLOWING` 与 1 级脆弱/虚弱并调用 `ShriekPhase4Visuals.syncEchoMark(target.getId(), 100);`；
    - 若本次命中的目标**已有未过期的蚀鸣印记**（或在印记期间死亡，`LivingDeathEvent` 监听），立即清除印记（`syncEchoMark(id, 0)`）并引爆 **二次回声连锁震荡**：对周围 `6.0D` 内最多 `necroStaff ? 5 : 3` 个非友方目标造成 `6.0F` 魔法伤害并逐个广播：
      `ShriekPhase4Visuals.triggerEchoChain(srcCenter.x, srcCenter.y, srcCenter.z, dstCenter.x, dstCenter.y, dstCenter.z, idx == 0);`
    - *提示*：多人联机环境下建议通过 `ModNetwork` 同步袋包中转发上述 4 个 `ShriekPhase4Visuals.*` 调用到周边追踪客户端；单机整合服直调静态方法亦可安全运行。

### 4. 黑书（Patchouli）与资源合并
- 将 `resources/` 下贴图、模型、声音 OGG、配方 JSON 及 `assets/goety/patchouli_books/black_book/{zh_cn,en_us}/entries/goetyarcana/*.json` 直接覆盖合入工程 `src/main/resources/`；
- 将 `sounds_phase4_patch.json` 与 `lang_patch_*.json` 合并入主 `sounds.json` 与 `zh_cn.json` / `en_us.json`。
