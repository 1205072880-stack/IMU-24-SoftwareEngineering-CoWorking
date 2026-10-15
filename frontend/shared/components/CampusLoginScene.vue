<script setup>
import { getCurrentInstance, onMounted, onUnmounted, ref } from "vue";
import background from "../assets/campus-dawn.png";

const host = ref(null);
const plane = ref({ width: 1672, height: 941, top: 0 });
const id = `campus-scene-${getCurrentInstance().uid}`;
let observer;
// One cover transform for the image and both effects keeps them registered on resize.
function fit() {
  if (!host.value) return;
  const { width, height } = host.value.getBoundingClientRect();
  const scale = Math.max(width / 1672, height / 941);
  plane.value = {
    width: 1672 * scale,
    height: 941 * scale,
    top: (height - 941 * scale) / 2,
  };
}
onMounted(() => {
  fit();
  observer = new ResizeObserver(fit);
  observer.observe(host.value);
});
onUnmounted(() => observer?.disconnect());
</script>

<template>
  <div ref="host" class="campus-login-scene" aria-hidden="true">
    <div
      class="scene-plane"
      :style="{
        width: plane.width + 'px',
        height: plane.height + 'px',
        top: plane.top + 'px',
      }"
    >
      <img
        class="scene-bg"
        :src="background"
        alt=""
        width="1672"
        height="941"
        fetchpriority="high"
        decoding="async"
        draggable="false"
      />
      <svg class="water-ripple-layer" viewBox="0 0 1672 941" focusable="false">
        <defs>
          <!-- The lake ends above the foreground glass ribbon. No effect touches the sky or branding. -->
          <clipPath :id="id + '-water'">
            <path
              d="M0 744 C330 733 760 742 1044 738 C960 778 776 809 553 852 C362 885 168 881 0 851 Z"
            />
          </clipPath>
          <linearGradient :id="id + '-fade'" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0" stop-color="white" stop-opacity="0" />
            <stop offset=".27" stop-color="white" stop-opacity=".9" />
            <stop offset=".75" stop-color="white" />
            <stop offset="1" stop-color="white" stop-opacity="0" />
          </linearGradient>
          <mask
            :id="id + '-soft-water'"
            maskUnits="userSpaceOnUse"
            x="0"
            y="733"
            width="1050"
            height="153"
          >
            <rect
              x="0"
              y="733"
              width="1050"
              height="153"
              :fill="'url(#' + id + '-fade)'"
            />
          </mask>
        </defs>
        <g
          :clip-path="'url(#' + id + '-water)'"
          :mask="'url(#' + id + '-soft-water)'"
          fill="none"
          stroke="#d7e7f3"
          stroke-width="1.1"
        >
          <g transform="translate(245 809)">
            <g class="water-ripple ripple-one">
              <ellipse rx="76" ry="7" />
              <ellipse rx="103" ry="10" opacity=".45" />
            </g>
          </g>
          <g transform="translate(535 784)">
            <g class="water-ripple ripple-two">
              <ellipse rx="68" ry="5.5" />
              <ellipse rx="99" ry="9" opacity=".42" />
            </g>
          </g>
          <g transform="translate(795 759)">
            <g class="water-ripple ripple-three">
              <ellipse rx="60" ry="4.5" />
              <ellipse rx="88" ry="7" opacity=".4" />
            </g>
          </g>
        </g>
      </svg>
      <svg
        class="right-flow-layer"
        viewBox="0 0 1672 941"
        focusable="false"
        fill="none"
      >
        <defs>
          <linearGradient :id="id + '-flow'" x1="0" y1="0" x2="1" y2="1">
            <stop stop-color="#cbdcf5" stop-opacity=".05" />
            <stop offset=".4" stop-color="#e2edfc" stop-opacity=".65" />
            <stop offset=".7" stop-color="#ead7bc" stop-opacity=".45" />
            <stop offset="1" stop-color="#d8e7f9" stop-opacity="0" />
          </linearGradient>
        </defs>
        <g
          :stroke="'url(#' + id + '-flow)'"
          stroke-width="1.35"
          stroke-linecap="round"
        >
          <path
            class="glass-flow flow-one"
            pathLength="1000"
            d="M1206 -8 C1324 69 1504 132 1678 231"
          />
          <path
            class="glass-flow flow-two"
            pathLength="1000"
            d="M1591 -8 C1600 136 1662 253 1642 366 C1613 511 1314 644 944 738"
          />
          <path
            class="glass-flow flow-three"
            pathLength="1000"
            d="M1017 755 C1191 698 1380 708 1496 756 C1582 791 1639 839 1682 878"
          />
        </g>
      </svg>
    </div>
  </div>
</template>

<style scoped>
.campus-login-scene {
  position: absolute;
  inset: 0;
  z-index: -1;
  overflow: hidden;
  pointer-events: none;
  background: #152b48;
}
.scene-plane {
  position: absolute;
  left: 0;
}
.scene-bg {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
  user-select: none;
}
.water-ripple-layer,
.right-flow-layer {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  pointer-events: none;
}
.water-ripple {
  transform-origin: 0 0;
  transform-box: view-box;
  opacity: 0;
  animation: lake-ripple 8s ease-out infinite;
}
.ripple-one {
  animation-delay: -2s;
}
.ripple-two {
  animation-duration: 10s;
  animation-delay: -6s;
}
.ripple-three {
  animation-duration: 11s;
  animation-delay: -8s;
}
@keyframes lake-ripple {
  0% {
    opacity: 0;
    transform: scale(0.45, 0.5);
  }
  22% {
    opacity: 0.28;
  }
  70% {
    opacity: 0.12;
  }
  100% {
    opacity: 0;
    transform: scale(2.2, 1.9);
  }
}
.glass-flow {
  stroke-dasharray: 170 830;
  stroke-dashoffset: 0;
  opacity: 0.48;
  animation: ribbon-flow 14s linear infinite;
}
.flow-two {
  animation-duration: 18s;
  animation-delay: -6s;
}
.flow-three {
  animation-duration: 16s;
  animation-delay: -11s;
}
@keyframes ribbon-flow {
  to {
    stroke-dashoffset: -1000;
  }
}
@media (prefers-reduced-motion: reduce) {
  .water-ripple,
  .glass-flow {
    animation: none;
    opacity: 0;
  }
}
</style>
