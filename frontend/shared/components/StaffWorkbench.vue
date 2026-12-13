<script setup>
defineProps({ items: { type: Array, required: true } });
</script>
<template>
  <section class="workbench" aria-label="常用功能">
    <router-link v-for="[route,title,icon,summary] of items" :key="route" :to="'/'+route" :aria-label="'进入'+title">
      <el-icon class="workbench-icon"><component :is="icon" /></el-icon>
      <div><h2>{{ title }}</h2><p>{{ summary }}</p></div>
      <el-icon><ArrowRight /></el-icon>
    </router-link>
  </section>
</template>
<style scoped>
.workbench { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(300px, 100%),1fr)); gap: 18px; }
.workbench a {
  display: flex; align-items: center; gap: 16px; background: white; padding: 25px 22px;
  border: 1px solid #dee7f2; border-radius: 16px; text-decoration: none; color: #183453;
  box-shadow: 0 6px 20px #13376e07; transition: transform .18s, border-color .18s;
}
.workbench h2 { font-size: 17px; margin: 0 0 8px; }
.workbench p { color: #566b87; margin: 0; font-size: 13px; line-height: 1.6; }
.workbench-icon { background: #eaf2ff; color: #215abc; height: 48px; width: 48px; border-radius: 14px; font-size: 23px; flex: none; }
.workbench a > :last-child { margin-left: auto; color: #597697; }
.workbench a:is(:focus-visible,:hover) { border-color: #8daee2; transform: translateY(-2px); }
@media (prefers-reduced-motion: reduce) { .workbench a { transition: none; transform: none !important; } }
</style>
