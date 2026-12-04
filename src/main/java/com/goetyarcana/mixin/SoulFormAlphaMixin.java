package com.goetyarcana.mixin;

import com.goetyarcana.client.fx.SoulFormVisualHandler;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 灵魂形态渐隐：让玩家本体随 10 秒倒计时平滑半透明，最后彻底消失。
 *
 * <p>只对"处于灵魂形态"的实体生效（{@link SoulFormVisualHandler#getBodyAlpha} 返回 1.0 时不动），
 * 其它实体仍走原版不透明渲染。</p>
 */
@Mixin(LivingEntityRenderer.class)
public abstract class SoulFormAlphaMixin<T extends LivingEntity, M extends EntityModel<T>> {

    @Shadow
    public abstract ResourceLocation getTextureLocation(T entity);

    @Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true, require = 0)
    private void goetyarcana$soulFormTranslucent(T entity, boolean bodyVisible, boolean translucent,
                                                 boolean glowing, CallbackInfoReturnable<RenderType> cir) {
        float alpha = SoulFormVisualHandler.getBodyAlpha(entity);
        if (alpha < 0.99F) {
            if (alpha <= 0.02F) {
                cir.setReturnValue(null);
            } else {
                cir.setReturnValue(RenderType.entityTranslucent(this.getTextureLocation(entity)));
            }
        }
    }

    @ModifyArg(
            method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"),
            index = 7,
            require = 0
    )
    private float goetyarcana$soulFormBodyAlpha(float originalAlpha, T entity) {
        float alpha = SoulFormVisualHandler.getBodyAlpha(entity);
        return alpha < 0.99F ? originalAlpha * alpha : originalAlpha;
    }
}
