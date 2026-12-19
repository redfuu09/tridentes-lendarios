package com.redfu.tridentes.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.redfu.tridentes.ModThrownTrident;
import com.redfu.tridentes.TridentesMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public class TridentesClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(TridentesMod.THROWN_TRIDENT, ThrownRenderer::new);
    }

    /** Modelo 3D voxel do projétil: cabo + guarda + 3 pontas, textura por variante. */
    public static class ThrownRenderer extends EntityRenderer<ModThrownTrident, ThrownRenderer.State> {
        public static class State extends EntityRenderState {
            int variant;
            float yRot, xRot;
        }

        public ThrownRenderer(EntityRendererProvider.Context ctx) {
            super(ctx);
            this.shadowRadius = 0.0f;
        }

        @Override public State createRenderState() { return new State(); }

        @Override
        public void extractRenderState(ModThrownTrident e, State s, float partial) {
            super.extractRenderState(e, s, partial);
            s.variant = e.variant().ordinal();
            s.yRot = Mth.lerp(partial, e.yRotO, e.getYRot());
            s.xRot = Mth.lerp(partial, e.xRotO, e.getXRot());
        }

        @Override
        public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            String[] names = {"royal_prismarine_trident", "kings_gold_trident", "living_abyss_trident"};
            Identifier tex = Identifier.fromNamespaceAndPath(TridentesMod.MOD_ID,
                    "textures/entity/" + names[s.variant] + ".png");
            pose.pushPose();
            pose.mulPose(new org.joml.Matrix4f().rotationY((float)Math.toRadians(s.yRot - 90f)));
            pose.mulPose(new org.joml.Matrix4f().rotationZ((float)Math.toRadians(s.xRot)));
            // modelo Blockbench ja vem em escala de blocos (comprimento ~2.06)
            int light = s.lightCoords;
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(tex),
                    (entry, consumer) -> draw(entry, consumer, light, s.variant));
            pose.popPose();
            super.submit(s, pose, collector, camera);
        }

        /** Desenha os elementos do modelo Blockbench da variante (mesmo JSON do item). */
        private void draw(PoseStack.Pose entry, VertexConsumer c, int light, int variant) {
            for (float[] e : TridentModelData.MODELS[variant]) {
                float x0 = e[0], y0 = e[1], z0 = e[2], x1 = e[3], y1 = e[4], z1 = e[5];
                // cantos BL,BR,TR,TL por face: north,south,east,west,up,down (espaco do modelo)
                float[][][] faces = {
                        {{x1,y0,z0},{x0,y0,z0},{x0,y1,z0},{x1,y1,z0}},
                        {{x0,y0,z1},{x1,y0,z1},{x1,y1,z1},{x0,y1,z1}},
                        {{x1,y0,z1},{x1,y0,z0},{x1,y1,z0},{x1,y1,z1}},
                        {{x0,y0,z0},{x0,y0,z1},{x0,y1,z1},{x0,y1,z0}},
                        {{x0,y1,z1},{x1,y1,z1},{x1,y1,z0},{x0,y1,z0}},
                        {{x0,y0,z0},{x1,y0,z0},{x1,y0,z1},{x0,y0,z1}}};
                float[][] normals = {{0,0,-1},{0,0,1},{1,0,0},{-1,0,0},{0,1,0},{0,-1,0}};
                for (int f = 0; f < 6; f++) {
                    float u0 = e[6 + f * 4] / 16f, v0 = e[7 + f * 4] / 16f;
                    float u1 = e[8 + f * 4] / 16f, v1 = e[9 + f * 4] / 16f;
                    float[][] uv = {{u0,v1},{u1,v1},{u1,v0},{u0,v0}};
                    float[] n = normals[f];
                    for (int i = 0; i < 4; i++) {
                        float[] v = faces[f][i];
                        // modelo (y = eixo do tridente) -> projetil (x = eixo, pontas em +x)
                        float px = (v[1] - 10.5f) / 16f;
                        float py = (8f - v[0]) / 16f;
                        float pz = (v[2] - 8f) / 16f;
                        c.addVertex(entry, px, py, pz)
                                .setColor(255, 255, 255, 255)
                                .setUv(uv[i][0], uv[i][1])
                                .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                                .setLight(light)
                                .setNormal(entry, n[1], -n[0], n[2]);
                    }
                }
            }
        }
    }
}
