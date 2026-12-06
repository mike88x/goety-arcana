package com.goetyarcana.item;

import com.Polarice3.Goety.common.items.magic.MagicFocus;
import com.goetyarcana.spell.BrimstoneRainSpell;

/** 硫火暴雨聚晶：吟唱 5 秒后抛射 10–20 枚带重力的狱火陨弹。 */
public class BrimstoneRainFocus extends MagicFocus {

    public BrimstoneRainFocus() {
        super(new BrimstoneRainSpell());
    }
}
