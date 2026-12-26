package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.OmniforgeRevenantEntity;
import com.goetyarcana.registry.ModDimensions;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import static com.goetyarcana.entity.OmniforgeRevenantEntity.*;

@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class OmniforgeFX {
    private static final ResourceLocation ATLAS = new ResourceLocation(GoetyArcanaMod.MOD_ID,"textures/gui/omniforge_boss_bar.png");
    private static final int[] FILL = {0,12,24,24,36,48,60,72,84};
    private static OmniforgeRevenantEntity boss;
    private static float trail;

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.level.dimension() != ModDimensions.DREAM_ARENA) {
            boss = null;
            return;
        }
        if (boss == null || boss.isRemoved() || boss.level() != mc.level || boss.distanceToSqr(mc.player) > 160*160) {
            boss = mc.level.getEntitiesOfClass(OmniforgeRevenantEntity.class,mc.player.getBoundingBox().inflate(150))
                    .stream().findFirst().orElse(null);
            trail = 0;
        }
        if (boss != null) trail = Math.max(boss.getEntityData().get(DATA_REAL_HP), trail - 3);
    }

    @SubscribeEvent public static void hud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (boss == null || boss.isRemoved() || mc.options.hideGui) return;
        var g = event.getGuiGraphics();
        var data = boss.getEntityData();
        int phase = boss.phase(), x = g.guiWidth()/2;
        boolean banish = boss.state() == BANISHING;
        boolean finale = phase==8 || banish;
        int frame = finale ? 96 : phase==1 ? 0 : phase<=3 ? 32 : 64;
        int top = 20, y = top + (finale ? 18 : 12);
        float max = data.get(DATA_MAX_HP), hp = data.get(DATA_REAL_HP);
        int width = Mth.clamp(Mth.ceil(200*hp/max),0,200);
        g.blit(ATLAS,x-120,1,0,finale?216:188,240,24,512,256);
        var title = boss.getType().getDescription().copy().append(" · ")
                .append(Component.translatable("omniforge.goetyarcana.phase."+(banish?0:phase)));
        float fit = Math.min(1F,193F / mc.font.width(title));
        g.pose().pushPose();
        g.pose().translate(x,13,0);
        g.pose().scale(fit,fit,1);
        g.drawCenteredString(mc.font,title,0,-4,0xffedd3);
        g.pose().popPose();
        g.blit(ATLAS,x-100,y,256,0,200,10,512,256);
        g.blit(ATLAS,x-100,y,256,96,Math.min(200,Mth.ceil(200*trail/max)),10,512,256);
        g.blit(ATLAS,x-100,y,256,FILL[phase],width,10,512,256);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        if (data.get(DATA_HARD_INVULN)) {
            g.blit(ATLAS,x-100,y,256,108,width,10,512,256);
            g.blit(ATLAS,x+104,5,346,168,16,16,512,256);
        }
        int floor = Math.round(200*data.get(DATA_PHASE_MIN_HP)/max);
        if (floor>0) g.blit(ATLAS,x-101+floor,y-1,276,192,3,12,512,256);
        g.blit(ATLAS,x-128,top,0,frame,256,finale?44:32,512,256);
        if (frame==64) g.blit(ATLAS,x-8,top,256,192,16,32,512,256);
        if (banish) g.blit(ATLAS,x-128,top,0,140,256,44,512,256);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        int mask = data.get(DATA_WEAKNESS_MASK), n = Integer.bitCount(mask);
        if (!banish) {
            g.drawString(mc.font,Mth.ceil(hp)+" / "+Math.round(max),x-100,y+15,0xd4eafd,true);
            int left = x-8*n;
            for (int i=0;i<11;i++) if ((mask & (1<<i))!=0) {
                g.blit(ATLAS,left,y+(n>2?26:14),256+18*(i%7),148+20*(i/7),16,16,512,256);
                left+=16;
            }
            g.blit(ATLAS,x+38,y+12,364,168,16,16,512,256);
            g.fill(x+54,y+15,x+104,y+25,0xff181129);
            g.blit(ATLAS,x+54,y+15,256,120,Math.round(50*data.get(DATA_ADAPTIVE_DR)/.62F),10,512,256);
            if (boss.attack()!=null) {
                int ticks = Math.max(0,boss.attack().windup-boss.actionTick());
                g.drawCenteredString(mc.font,Component.translatable("omniforge.goetyarcana.attack."+boss.attack().id,
                        (ticks+1)/2/10.0),x,y+(n>2?45:32),boss.attack().color);
            }
        }
    }

    @SubscribeEvent public static void draw(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES || boss==null || boss.isRemoved()) return;
        var move = boss.attack();
        if (move==null && boss.state()==COMBAT && boss.column().isEmpty()) return;
        PoseStack pose = event.getPoseStack();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        Vec3 camera = event.getCamera().getPosition();
        boss.column().ifPresent(block -> {
            Vec3 pos = Vec3.atBottomCenterOf(block).subtract(camera);
            pose.pushPose();
            pose.translate(pos.x,pos.y+.08,pos.z);
            ring(vc,pose,1.4F,1.55F,0xffd768,240);
            ring(vc,pose,0,1.4F,0xffd768,45);
            pose.translate(0,(boss.tickCount%40+event.getPartialTick())*.1F,0);
            ring(vc,pose,.33F,.41F,0xfff4bb,230);
            pose.popPose();
        });
        if (move==null && boss.state()==COMBAT) {
            buffers.endBatch(RenderType.lightning());
            return;
        }
        pose.pushPose();
        float frame = boss.actionTick()+event.getPartialTick();
        Vec3 origin = (move == null ? boss.position() : boss.aim()).subtract(camera);
        pose.translate(origin.x,origin.y+.065,origin.z);
        if (move != null) {
            float charge = Math.min(1,frame/move.windup);
            for (var zone : move.zones(Vec3.ZERO)) {
                pose.pushPose();
                pose.translate(zone.center().x,0,zone.center().z);
                float a=(float)zone.inner(), b=(float)zone.outer();
                ring(vc,pose,a,b,move.color,move.heavy?55:30);
                ring(vc,pose,b-.13F,b,move.color,230);
                if (a>0) ring(vc,pose,a,a+.13F,move.color,230);
                float rim=Mth.lerp(charge,a,b);
                ring(vc,pose,Math.max(a,rim-.08F),rim,0xffe5bb,190);
                pose.popPose();
            }
        } else {
            boolean end=boss.state()==BANISHING;
            float r=end?6:4;
            ring(vc,pose,r-.12F,r,0xbc66ff,230);
            ring(vc,pose,r-.42F,r-.35F,0xffcf64,215);
            for (int i=0;i<8;i++) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(i*45+(end?0:frame*1.5F)));
                pose.translate(0,0,r-.2);
                ring(vc,pose,.31F,.38F,0xffcc63,225);
                if (end) {
                    float rise=Math.min(5,frame*.06F)+2;
                    float len=Mth.sqrt((r-.2F)*(r-.2F)+rise*rise);
                    pose.mulPose(Axis.XP.rotation((float)Math.atan2(rise,r-.2F)));
                    for(int k=0;k<24;k++) {
                        pose.pushPose();
                        pose.translate(0,0,-len*k/24);
                        pose.mulPose(Axis.ZP.rotationDegrees(k%2==0?30:120));
                        pose.scale(1,1,1.45F);
                        ring(vc,pose,.095F,.145F,k%2==0?0xffd470:0xb877ff,235);
                        pose.popPose();
                    }
                }
                pose.popPose();
            }
            if (end) {
                pose.translate(0,9,0);
                ring(vc,pose,.3F,2.3F,0xd49bff,135);
                ring(vc,pose,2.4F,2.55F,0xffcd67,255);
            }
        }
        pose.popPose();
        buffers.endBatch(RenderType.lightning());
    }

    private static void ring(VertexConsumer v, PoseStack p, float inner, float outer, int rgb, int alpha) {
        int steps=outer<.5F?12:64;
        Matrix4f m=p.last().pose();
        for (int i=0;i<steps;i++) {
            float a=Mth.TWO_PI*i/steps,b=Mth.TWO_PI*(i+1)/steps;
            point(v,m,a,inner,rgb,alpha); point(v,m,b,inner,rgb,alpha);
            point(v,m,b,outer,rgb,alpha); point(v,m,a,outer,rgb,alpha);
        }
    }

    private static void point(VertexConsumer v,Matrix4f m,float angle,float r,int color,int alpha) {
        v.vertex(m,r*Mth.cos(angle),0,r*Mth.sin(angle)).color(color>>16,(color>>8)&255,color&255,alpha).endVertex();
    }
}
