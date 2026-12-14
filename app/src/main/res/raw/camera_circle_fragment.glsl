#extension GL_OES_EGL_image_external : require
precision mediump float;
uniform samplerExternalOES uObject;
uniform sampler2D uSampler;
uniform float uAlpha;
varying vec2 vTextureCoord;
varying vec2 vTextureObjectCoord;
void main() {
  vec4 baseColor = texture2D(uSampler, vTextureCoord);
  float distanceFromCenter = distance(vTextureObjectCoord, vec2(0.5, 0.5));
  float mask = 1.0 - smoothstep(0.485, 0.5, distanceFromCenter);
  vec2 cameraUv = vec2(0.125 + vTextureObjectCoord.x * 0.75, vTextureObjectCoord.y);\n  vec4 cameraColor = texture2D(uObject, cameraUv);
  gl_FragColor = mix(baseColor, cameraColor, cameraColor.a * uAlpha * mask);
}
