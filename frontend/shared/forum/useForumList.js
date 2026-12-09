import { onBeforeUnmount, ref } from "vue";

// Abort stale reads on changes of category, query or detail. Actions use their own requests.
export function useForumList(read) {
  const items = ref([]);
  const page = ref(0);
  const hasMore = ref(false);
  const loading = ref(false);
  const error = ref("");
  let active;
  let disposed = false;

  function cancel() {
    active?.abort();
    active = undefined;
    loading.value = false;
  }

  async function load(append = false) {
    if (disposed || (append && (!hasMore.value || loading.value))) return;
    cancel();
    const controller = new AbortController();
    active = controller;
    loading.value = true;
    error.value = "";
    const nextPage = append ? page.value + 1 : 1;
    if (!append) {
      items.value = [];
      hasMore.value = false;
      page.value = 0;
    }
    try {
      const data = await read(nextPage, controller.signal);
      if (controller.signal.aborted) return;
      const existing = new Set(items.value.map((item) => item.id));
      items.value = append ? [...items.value, ...data.items.filter((item) => !existing.has(item.id))] : data.items;
      page.value = data.page;
      hasMore.value = data.hasMore;
    } catch (problem) {
      if (!controller.signal.aborted) error.value = problem.message;
    } finally {
      if (active === controller) {
        active = undefined;
        loading.value = false;
      }
    }
  }

  onBeforeUnmount(() => {
    disposed = true;
    cancel();
  });
  return { items, page, hasMore, loading, error, load, cancel };
}
