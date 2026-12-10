package com.goetyarcana.block;

import net.minecraft.util.StringRepresentable;

/**
 * 尖啸祭坛三件套的运行阶段：
 * <ul>
 *   <li>{@code DORMANT}：未成型（暗哑沉睡态）；</li>
 *   <li>{@code READY}：5×5×4 多方块搭建成型（幽青微光就绪态，比较器输出 7）；</li>
 *   <li>{@code ACTIVE}：尖啸之夜唤醒激活（魂火燃起 + 符文脉动 + 3D 棱晶核心，比较器输出 15）。</li>
 * </ul>
 */
public enum ShriekAltarStage implements StringRepresentable {

    DORMANT("dormant"),
    READY("ready"),
    ACTIVE("active");

    private final String serializedName;

    ShriekAltarStage(String serializedName) {
        this.serializedName = serializedName;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public boolean isActive() {
        return this == ACTIVE;
    }

    public boolean isReadyOrActive() {
        return this == READY || this == ACTIVE;
    }
}
