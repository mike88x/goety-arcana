package com.goetyarcana.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.EquipmentSlot;

import java.util.NoSuchElementException;

/**
 * 按装备槽隐藏不属于该槽的装饰件。
 *
 * <p>盔甲模型是"整只人"的模型，Forge 只按槽位决定显示哪些基础部位；
 * 但装饰件（胸甲片、肩甲、靴筒…）挂在 body/leg 下，会跟着一起显示——
 * 于是"只穿护腿"时看起来像穿了整套胸甲。这里按名字逐件显隐。</p>
 */
public final class ArmorPartMask {

    private ArmorPartMask() {
    }

    public static void apply(HumanoidModel<?> model, String set, EquipmentSlot slot) {
        model.setAllVisible(false);
        switch (slot) {
            case HEAD -> {
                model.head.visible = true;
                model.hat.visible = true;
            }
            case CHEST -> {
                model.body.visible = true;
                model.rightArm.visible = true;
                model.leftArm.visible = true;
                if ("void".equals(set)) {
                    hide(model.body, "void_tasset_c", "void_tasset_r", "void_tasset_l");
                }
            }
            case LEGS -> {
                model.body.visible = true;
                model.rightLeg.visible = true;
                model.leftLeg.visible = true;
                if ("void".equals(set)) {
                    hide(model.body, "void_chest_armor", "void_pauldron_l", "void_pauldron_r",
                            "void_pauldron_l_cap", "void_pauldron_r_cap", "void_cape");
                    hide(model.rightLeg, "void_boot_r");
                    hide(model.leftLeg, "void_boot_l");
                } else {
                    hide(model.body, "soul_chest_armor", "soul_seam_l", "soul_seam_r");
                }
            }
            default -> {
                model.rightLeg.visible = true;
                model.leftLeg.visible = true;
                if ("void".equals(set)) {
                    hide(model.rightLeg, "void_thigh_r", "void_knee_r");
                    hide(model.leftLeg, "void_thigh_l", "void_knee_l");
                }
            }
        }
    }

    private static void hide(ModelPart parent, String... names) {
        for (String name : names) {
            try {
                parent.getChild(name).visible = false;
            } catch (NoSuchElementException ignored) {
                // 该套装没有这个部件，忽略
            }
        }
    }
}
