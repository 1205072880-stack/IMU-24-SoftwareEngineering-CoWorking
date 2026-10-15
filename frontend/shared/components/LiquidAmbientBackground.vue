<template>
  <div class="liquid-ambience" aria-hidden="true">
    <i class="ambient-orb ambient-orb-blue"></i>
    <i class="ambient-orb ambient-orb-violet"></i>
  </div>
</template>
<style scoped>
.liquid-ambience {
  position: absolute;
  inset: 0;
  overflow: hidden;
  z-index: -1;
  pointer-events: none;
}
.ambient-orb {
  position: absolute;
  display: block;
  width: min(560px, 65vw);
  height: 520px;
  border-radius: 50%;
  filter: blur(48px);
  pointer-events: none;
}
.ambient-orb-blue {
  left: 59%;
  top: 13%;
  background: radial-gradient(
    ellipse,
    #6d93cf70,
    #4866a136 44%,
    transparent 72%
  );
  animation: liquid-blue-drift var(--liquid-blue-period, 16s) ease-in-out
    infinite;
}
.ambient-orb-violet {
  left: 43%;
  top: 42%;
  background: radial-gradient(
    ellipse,
    #8073af66,
    #62539130 43%,
    transparent 72%
  );
  animation: liquid-violet-drift var(--liquid-violet-period, 19s) ease-in-out
    infinite;
}
@keyframes liquid-blue-drift {
  0%,
  100% {
    transform: translate3d(-18px, 12px, 0) scale(1);
  }
  50% {
    transform: translate3d(24px, -20px, 0) scale(1.05);
  }
}
@keyframes liquid-violet-drift {
  0%,
  100% {
    transform: translate3d(16px, -10px, 0) scale(1.04);
  }
  50% {
    transform: translate3d(-24px, 22px, 0) scale(1);
  }
}
@media (max-width: 860px) {
  .ambient-orb {
    width: 420px;
    height: 460px;
  }
  .ambient-orb-blue {
    left: 14%;
    top: 27%;
  }
  .ambient-orb-violet {
    left: -34%;
    top: 49%;
  }
}
@media (prefers-reduced-motion: reduce) {
  .ambient-orb {
    animation: none;
  }
}
</style>
