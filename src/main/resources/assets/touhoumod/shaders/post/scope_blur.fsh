#version 330
#extension GL_ARB_separate_shader_objects : require

// 르무엔 조준경: 가운데는 또렷하고 바깥으로 갈수록 서서히 흐려진다. 밝기는 바꾸지 않는다
// (원의 크기는 ScopeHud의 SCREEN_PART와 같아야 한다)

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

// BlurDir = 흐리는 방향, Radius = 가장 바깥의 흐림 반지름 (화면 높이 비율)
layout(std140) uniform ScopeBlurConfig {
    vec2 BlurDir;
    float Radius;
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

const float SCREEN_PART = 0.92;
// 흐려지기 시작하는 곳과 가장 흐려지는 곳 (조준경 원 반지름 = 1). 넓을수록 경계가 안 보인다
const float CLEAR = 0.72;
const float FULL = 1.45;

void main() {
    float fromCenter = length((texCoord - 0.5) * OutSize) / (min(OutSize.x, OutSize.y) * 0.5 * SCREEN_PART);
    vec4 sharp = texture(InSampler, texCoord);
    if (fromCenter <= CLEAR) {
        fragColor = sharp;
        return;
    }
    float pixels = smoothstep(CLEAR, FULL, fromCenter) * Radius * InSize.y;
    vec2 texel = BlurDir / InSize;
    vec4 sum = vec4(0.0);
    float weight = 0.0;
    for (int i = -8; i <= 8; i++) {
        float k = float(i) / 8.0;
        float w = exp(-2.5 * k * k);
        sum += texture(InSampler, texCoord + texel * k * pixels) * w;
        weight += w;
    }
    fragColor = sum / weight;
}
