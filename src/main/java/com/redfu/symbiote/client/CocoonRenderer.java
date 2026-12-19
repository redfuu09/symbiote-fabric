package com.redfu.symbiote.client;

import com.geckolib.animatable.GeoAnimatable;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.instance.InstancedAnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.constant.DataTickets;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoObjectRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redfu.symbiote.block.SymbioteBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * fabric.80 (Davi): casulo de morte é o modelo Blockbench v001 aprovado
 * (ovo de gosma preta, fenda com dentes, tentáculos abraçando),
 * respirando em loop. Substitui o cubo com textura antiga.
 * Escala 0,62: geo 19,4 x 25,2 x 18,5 -> ~12 x 15,6 x 11,5 no bloco,
 * centrado (centro do geo x+0,6/z+1,06 compensado no translate).
 */
public class CocoonRenderer implements BlockEntityRenderer<SymbioteBlocks.CocoonBlockEntity, CocoonRenderer.State> {

    public static class State extends BlockEntityRenderState {
        SymbioteBlocks.CocoonBlockEntity be;
        float age;
    }

    public CocoonRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public State createRenderState() { return new State(); }

    @Override
    public void extractRenderState(SymbioteBlocks.CocoonBlockEntity be, State state, float partial,
                                   Vec3 cameraPos,
                                   net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderState.extractBase(be, state, overlay);
        state.be = be;
        Minecraft mc = Minecraft.getInstance();
        state.age = mc.level != null ? mc.level.getGameTime() + partial : partial;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        BlockPos pos = state.be.getBlockPos();
        Anim anim = ANIMS.computeIfAbsent(pos.asLong(), k -> new Anim());
        anim.age = state.age;
        pose.pushPose();
        pose.translate(0.477, 0, 0.459);
        pose.scale(0.62f, 0.62f, 0.62f);
        renderer().performRenderPass(anim, state.be, pose, collector, camera,
                state.lightCoords, 1f, (info, snapshots) -> {});
        pose.popPose();
    }

    private static final Map<Long, Anim> ANIMS = new HashMap<>();
    private static ObjRenderer renderer;

    private static ObjRenderer renderer() {
        if (renderer == null) renderer = new ObjRenderer();
        return renderer;
    }

    private static final class Anim implements GeoAnimatable {
        private final AnimatableInstanceCache cache = new InstancedAnimatableInstanceCache(this);
        float age;

        @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
            controllers.add(new AnimationController<>("main", 3, test ->
                    test.setAndContinue(RawAnimation.begin()
                            .thenLoop("animation.simbionte_casulo_morte.respirando"))));
        }

        @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
    }

    private static final class ObjRenderer extends GeoObjectRenderer<Anim, Object, GeoRenderState> {
        ObjRenderer() {
            super(new GeoModel<>() {
                @Override public Identifier getModelResource(GeoRenderState s) {
                    return Identifier.fromNamespaceAndPath("symbiote", "casulo_morte");
                }
                @Override public Identifier getTextureResource(GeoRenderState s) {
                    return Identifier.fromNamespaceAndPath("symbiote",
                            "textures/block/casulo_morte_v001.png");
                }
                @Override public Identifier getAnimationResource(Anim a) {
                    return Identifier.fromNamespaceAndPath("symbiote", "casulo_morte");
                }
            });
        }

        @Override public RenderType getRenderType(GeoRenderState state, Identifier texture) {
            return RenderTypes.entityTranslucent(texture);
        }

        @Override public void addRenderData(Anim animatable, Object related,
                                            GeoRenderState state, float partialTick) {
            state.addGeckolibData(DataTickets.TICK, (double) animatable.age);
        }
    }
}
