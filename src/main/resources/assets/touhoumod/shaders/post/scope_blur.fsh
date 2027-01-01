#version 330
#extension GL_ARB_separate_shader_objects : require

// 르무엔 조준경: 원 안은 그대로 두고, 바깥은 흐리고 조금 어둡게 (원의 크기는 ScopeHud의 SCREEN_PART와 같아야 한다)

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

// BlurDir = 흐리는 방향, Radius = 흐림 반지름 (화면 높이 비율), Shade = 바깥 밝기 (1 = 그대로)
layout(std140) uniform ScopeBlurConfig {
    vec2 BlurDir;
    float Radius;
    float Shade;
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

const float SCREEN_PART = 0.92;

void main() {
    float fromCenter = length((texCoord - 0.5) * OutSize) / (min(OutSize.x, OutSize.y) * 0.5 * SCREEN_PART);
    vec4 sharp = texture(InSampler, texCoord);
    if (fromCenter <= 0.99) {
        fragColor = sharp;
        return;
    }
    float outside = smoothstep(0.99, 1.01, fromCenter);
    float pixels = max(1.0, Radius * InSize.y);
    vec2 texel = BlurDir / InSize;
    vec4 sum = vec4(0.0);
    float weight = 0.0;
    for (int i = -8; i <= 8; i++) {
        float k = float(i) / 8.0;
        float w = exp(-2.5 * k * k);
        sum += texture(InSampler, texCoord + texel * k * pixels) * w;
        weight += w;
    }
    vec4 blurred = sum / weight;
    blurred.rgb *= mix(1.0, Shade, outside);
    fragColor = mix(sharp, blurred, outside);
}
