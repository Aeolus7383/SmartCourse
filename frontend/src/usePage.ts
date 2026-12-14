import { onBeforeUnmount, onMounted, ref } from "vue";
import { get, errorText, type Page } from "./api";
import type { Row } from "./workspace";

export function usePage(path: () => string, params: () => object, size = 10) {
  const rows = ref<Row[]>([]),
    total = ref(0),
    page = ref(1),
    loading = ref(false),
    error = ref("");
  let active: AbortController | undefined;
  async function load(number = 1) {
    active?.abort();
    const current = new AbortController();
    active = current;
    loading.value = true;
    error.value = "";
    try {
      const result = await get<Page<Row>>(
        path(),
        { ...params(), page: number, size },
        current.signal,
      );
      if (current.signal.aborted) return;
      rows.value = result.items;
      total.value = result.total;
      page.value = number;
      if (number > 1 && !result.items.length && result.total > 0)
        await load(Math.ceil(result.total / size));
    } catch (e) {
      if (!current.signal.aborted) error.value = errorText(e);
    } finally {
      if (!current.signal.aborted) loading.value = false;
    }
  }
  onMounted(() => load());
  onBeforeUnmount(() => active?.abort());
  return { rows, total, page, size, loading, error, load };
}
export async function allPages(path: string, params: object) {
  const first = await get<Page<Row>>(path, { ...params, page: 1, size: 100 });
  const rows = first.items;
  for (let page = 2; (page - 1) * 100 < first.total; page++) {
    const next = await get<Page<Row>>(path, { ...params, page, size: 100 });
    rows.push(...next.items);
  }
  return rows;
}
