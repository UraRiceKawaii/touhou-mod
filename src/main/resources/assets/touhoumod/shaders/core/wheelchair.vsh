#version 330
#extension GL_ARB_separate_shader_objects : require

// 르무엔 휠체어: 단단한 하얀색 모델. ModelViewMat = 시야 회전 * 모델, TextureMat = 모델 (카메라 기준 좌표로),
// ModelOffset.xy = 블록, 하늘 빛 (0~240)
#include <minecraft:light.glsl>
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec3 Normal;

uniform sampler2D Sampler2;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 vertexColor;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    vec3 world = (TextureMat * vec4(Position, 1.0)).xyz;
    sphericalVertexDistance = fog_spherical_distance(world);
    cylindricalVertexDistance = fog_cylindrical_distance(world);

    vec3 normal = normalize(mat3(TextureMat) * Normal);
    vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, normal, Color)
            * sample_lightmap(Sampler2, ivec2(ModelOffset.xy));
}
