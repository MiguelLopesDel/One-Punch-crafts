#version 330 core

// A manga page laid over the live frame: white paper and one wide, black-bordered panel
// holding the frozen frame.

uniform sampler2D DiffuseSampler;
uniform sampler2D PanelSampler;
uniform vec2 OutSize;
uniform float Page;

in vec2 texCoord;
out vec4 fragColor;

const float BORDER_PX = 5.0;
const vec2 PANEL_LO = vec2(0.06, 0.14);
const vec2 PANEL_HI = vec2(0.94, 0.86);

void main() {
    vec3 live = texture(DiffuseSampler, texCoord).rgb;
    if (Page <= 0.001) {
        fragColor = vec4(live, 1.0);
        return;
    }
    // paper with a faint gradient of tone toward the edges
    vec2 c = texCoord - 0.5;
    vec3 page = vec3(0.97, 0.965, 0.94) - 0.05 * dot(c, c);
    if (all(greaterThanEqual(texCoord, PANEL_LO)) && all(lessThanEqual(texCoord, PANEL_HI))) {
        vec2 sizePx = (PANEL_HI - PANEL_LO) * OutSize;
        vec2 px = (texCoord - PANEL_LO) * OutSize;
        if (min(min(px.x, px.y), min(sizePx.x - px.x, sizePx.y - px.y)) < BORDER_PX) {
            page = vec3(0.0);
        } else {
            // the frozen frame cropped to the panel's shape
            vec2 local = (texCoord - PANEL_LO) / (PANEL_HI - PANEL_LO);
            float k = (sizePx.x / sizePx.y) / (OutSize.x / OutSize.y);
            vec2 src = k > 1.0 ? vec2(local.x, 0.5 + (local.y - 0.5) / k) : vec2(0.5 + (local.x - 0.5) * k, local.y);
            page = texture(PanelSampler, src).rgb;
        }
    }
    fragColor = vec4(mix(live, page, clamp(Page, 0.0, 1.0)), 1.0);
}
