package com.redfu.symbiote.client;

import com.redfu.symbiote.entity.SymbioteEntities;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.resources.Identifier;

/** Etapa 8: renderizadores das entidades próprias, texturas desenhadas por código. */
public final class SymbioteEntityRenderers {
    private SymbioteEntityRenderers() {}

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath("symbiote", "textures/entity/" + name + ".png");
    }

    public static class InfectedZombieRenderer extends HumanoidMobRenderer<
            SymbioteEntities.InfectedZombieEntity, ZombieRenderState, ZombieModel<ZombieRenderState>> {
        public InfectedZombieRenderer(EntityRendererProvider.Context ctx) {
            super(ctx, new ZombieModel<>(ctx.bakeLayer(ModelLayers.ZOMBIE)), 0.55f);
        }
        @Override public ZombieRenderState createRenderState() { return new ZombieRenderState(); }
        @Override public Identifier getTextureLocation(ZombieRenderState state) { return tex("infected_zombie"); }
    }

    public static class WildHostRenderer extends HumanoidMobRenderer<
            SymbioteEntities.WildHostEntity, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
        public WildHostRenderer(EntityRendererProvider.Context ctx) {
            super(ctx, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER)), 0.6f);
        }
        @Override public HumanoidRenderState createRenderState() { return new HumanoidRenderState(); }
        @Override public Identifier getTextureLocation(HumanoidRenderState state) { return tex("wild_host"); }
    }

    public static class NavigatorRenderer extends HumanoidMobRenderer<
            SymbioteEntities.NavigatorEntity, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
        public NavigatorRenderer(EntityRendererProvider.Context ctx) {
            super(ctx, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER)), 0.25f);
        }
        @Override public HumanoidRenderState createRenderState() { return new HumanoidRenderState(); }
        @Override public Identifier getTextureLocation(HumanoidRenderState state) { return tex("navigator"); }
    }
}
