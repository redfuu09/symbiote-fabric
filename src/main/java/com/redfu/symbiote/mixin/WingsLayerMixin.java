package com.redfu.symbiote.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.redfu.symbiote.SymbioteMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.object.equipment.ElytraModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.layers.WingsLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * fabric.87: asas E4 desenhadas sem item no peito, por cima do
 * peitoral real equipado. Mesmo modelo/textura/pose do WingsLayer
 * vanilla (fechada = capa v003, aberta = planar), so a fonte muda:
 * estado do simbionte em vez do item no slot chest.
 */
@Mixin(WingsLayer.class)
public abstract class WingsLayerMixin {
    @Shadow @Final private ElytraModel elytraModel;
    @Shadow @Final private ElytraModel elytraBabyModel;
    @Shadow @Final private EquipmentLayerRenderer equipmentRenderer;

    @Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/SubmitNodeCollector;I"
            + "Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V",
            at = @At("HEAD"), cancellable = true)
    private void symbiote$wingsWithoutChestplate(PoseStack pose, SubmitNodeCollector collector,
                                                  int light, HumanoidRenderState state,
                                                  float yRot, float xRot, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (!(state instanceof AvatarRenderState avatar)) return;
        Entity entity = mc.level.getEntity(avatar.id);
        if (!(entity instanceof Player player)) return;
        if (!SymbioteMod.symbioteElytraActive(player)) return;
        ResourceKey<EquipmentAsset> asset = ResourceKey.create(EquipmentAssets.ROOT_ID,
                Identifier.fromNamespaceAndPath(SymbioteMod.MOD_ID, "black_elytra"));
        pose.pushPose();
        pose.translate(0.0f, 0.0f, 0.125f);
        equipmentRenderer.renderLayers(EquipmentClientInfo.LayerType.WINGS, asset,
                state.isBaby ? elytraBabyModel : elytraModel, state,
                new ItemStack(SymbioteMod.BLACK_ELYTRA), pose, collector, light,
                null, state.outlineColor, 0);
        pose.popPose();
        ci.cancel();
    }
}
