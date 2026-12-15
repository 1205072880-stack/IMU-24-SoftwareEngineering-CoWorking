<script setup>
import { onBeforeUnmount, ref } from "vue";
import AppIcon from "./AppIcon.vue";

const dialog = ref(null);
const player = ref(null);
const failed = ref(false);
const source = import.meta.env.BASE_URL + "videos/imu-presentation.mp4";

function playFilm() {
  const video = player.value;
  failed.value = false;
  dialog.value.showModal();
  // Only attach the film on demand so visiting the login page transfers no video.
  video.src = source;
  video.play().catch((error) => {
    if (error.name !== "AbortError" && error.name !== "NotAllowedError") {
      failed.value = true;
    }
  });
}

function stopFilm() {
  const video = player.value;
  video.pause();
  video.removeAttribute("src");
  video.load();
}

onBeforeUnmount(stopFilm);
</script>

<template>
  <button type="button" class="watch-film" aria-haspopup="dialog" @click="playFilm">
    <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
      <circle cx="12" cy="12" r="10" fill="none" stroke="currentColor" stroke-width="1.6" />
      <path d="M9.5 7.9a.6.6 0 0 1 .92-.51l6.12 4.1a.61.61 0 0 1 0 1.02l-6.12 4.1a.6.6 0 0 1-.92-.51z" />
    </svg>
    观看宣传片 <span>01:53</span>
  </button>

  <Teleport to="body">
    <dialog ref="dialog" class="film" aria-labelledby="film-title"
      @click.self="dialog.close()" @close="stopFilm">
      <div class="film-bar">
        <strong id="film-title">校园订餐系统 · 宣传片</strong>
        <button type="button" autofocus aria-label="关闭宣传片" @click="dialog.close()">
          <AppIcon name="close" />
        </button>
      </div>
      <div class="screen">
        <video ref="player" v-show="!failed" controls playsinline preload="none"
          aria-label="校园订餐系统宣传片" @error="failed = true"></video>
        <div v-if="failed" role="alert">
          宣传片加载失败，请检查网络后重试。
          <button type="button" @click="playFilm">重新播放</button>
        </div>
      </div>
    </dialog>
  </Teleport>
</template>

<style scoped>
.auth-mode .topbar .watch-film {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-height: 36px;
  padding: 7px 14px;
  white-space: nowrap;
  border: 1px solid #dcecff52;
  border-radius: 999px;
  background: linear-gradient(130deg, #d6eaff29, #b0ceff12), #0c264b55;
  box-shadow: inset 0 1px #ffffff18, 0 3px 14px #0616321f;
  color: #f6fbff;
  font-size: 13px;
}
.watch-film span {
  padding-left: 9px;
  border-left: 1px solid #d9e8ff4a;
  color: #d5e6ff;
  font: 500 12px/1.1 system-ui;
  font-variant-numeric: tabular-nums;
}
.auth-mode .topbar .watch-film:hover {
  background: #dcecff38;
  border-color: #e3f2ff9c;
  transform: translateY(-1px);
}
:global(html:has(.film[open])) { overflow: hidden; }
.film {
  width: min(92vw, 1280px, calc((92dvh - 56px) * 16 / 9));
  max-width: none;
  padding: 0;
  border: 1px solid #cde0ff40;
  border-radius: 18px;
  background: #101a2b;
  color: #eff5ff;
  box-shadow: 0 28px 100px #03071499;
  overflow: hidden;
  color-scheme: dark;
}
.film::backdrop {
  background: #030c1bc9;
  backdrop-filter: blur(12px);
}
.film-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 9px 12px 9px 20px;
  font-size: 14px;
}
.film button {
  padding: 8px;
  border-radius: 12px;
  color: inherit;
  background: #ffffff12;
  border: 0;
}
.film button:hover { background: #ffffff32; }
.film button:focus-visible { outline-color: #96c7ff; }
.screen {
  display: grid;
  place-items: center;
  aspect-ratio: 16 / 9;
  background: #070b12;
}
.screen video { display: block; width: 100%; height: 100%; object-fit: contain; }
.screen [role="alert"] { padding: 16px; text-align: center; }
@media (max-width: 480px) {
  .watch-film span { display: none; }
  .auth-mode .topbar .watch-film { padding-inline: 10px; gap: 5px; }
}
@media (prefers-reduced-motion: no-preference) {
  .film[open] { animation: film-in 240ms cubic-bezier(.18,.82,.32,1); }
}
@keyframes film-in {
  from { opacity: 0; transform: translateY(12px) scale(.97); }
}
</style>
