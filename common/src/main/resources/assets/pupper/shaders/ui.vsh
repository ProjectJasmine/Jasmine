#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform UiData {
    vec4 Target;
    vec4 Bounds;
    vec4 Radii;
    vec4 Style;
    vec4 GradientAxis;
    vec4 GradientColors[3];
    vec4 Stops;
    vec4 Clips[64];
};
layout(location = 0) in vec2 DevicePosition;
layout(location = 1) in vec2 LocalPosition;
layout(location = 2) in vec2 UV;
layout(location = 3) in vec4 Color;
layout(location = 4) in vec4 UvBounds;
layout(location = 0) out vec2 localPoint;
layout(location = 1) out vec2 devicePoint;
layout(location = 2) out vec2 texCoord;
layout(location = 3) out vec4 vertexColor;
layout(location = 4) flat out vec4 uvBounds;

void main() {
    vec2 position = (DevicePosition - Target.zw) / Target.xy;
    gl_Position = vec4(position * 2.0 - 1.0, 0.0, 1.0);
    localPoint = LocalPosition;
    devicePoint = DevicePosition;
    texCoord = UV;
    vertexColor = Color;
    uvBounds = UvBounds;
}
