import { ref } from 'vue';
import { getQaModuleList } from '@/api/MyApi/qa';
import { getUserList } from '@/api/MyApi/user';

export function usePreviewLookup(projectId: () => number | undefined) {
  const users = ref<Record<number, string>>({});
  const modules = ref<Record<number, string>>({});
  let pending: Promise<void> | null = null;

  async function load(): Promise<void> {
    if (pending) return pending;
    pending = (async () => {
      const pid = projectId();
      const [userRes, moduleRes] = await Promise.allSettled([
        getUserList(),
        pid ? getQaModuleList(pid) : Promise.resolve(null),
      ]);
      if (userRes.status === 'fulfilled') {
        const payload: any = userRes.value;
        const rows = payload?.data?.records || payload?.data || [];
        if (Array.isArray(rows)) {
          const map: Record<number, string> = {};
          rows.forEach((u: any) => {
            const id = Number(u?.id);
            if (Number.isInteger(id) && id > 0) {
              map[id] = u.nickname || u.username || '';
            }
          });
          users.value = map;
        }
      }
      if (moduleRes.status === 'fulfilled') {
        const payload: any = moduleRes.value;
        const rows = payload?.data?.records || payload?.data || [];
        if (Array.isArray(rows)) {
          const map: Record<number, string> = {};
          rows.forEach((m: any) => {
            const id = Number(m?.id);
            if (Number.isInteger(id) && id > 0) {
              map[id] = m.moduleName || '';
            }
          });
          modules.value = map;
        }
      }
    })();
    return pending;
  }

  function userName(id: any): string {
    if (id == null || id === '') return '-';
    const n = Number(id);
    if (!Number.isInteger(n) || n <= 0) return '-';
    return users.value[n] || `#${n}`;
  }

  function moduleName(id: any): string {
    if (id == null || id === '') return '-';
    const n = Number(id);
    if (!Number.isInteger(n) || n <= 0) return '-';
    return modules.value[n] || `#${n}`;
  }

  return { load, userName, moduleName };
}
