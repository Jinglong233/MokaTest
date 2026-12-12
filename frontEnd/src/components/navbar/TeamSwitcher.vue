<template>
  <Dropdown
    v-if="visible"
    :trigger="['click']"
    placement="bottomLeft"
    :menu="{ items: menuItems }"
    @menu-click="handleMenuClick"
  >
    <Button type="text" size="small" class="team-switcher-trigger">
      <template #icon>
        <icon-apps />
      </template>
      <span class="team-name">{{ currentTeamName }}</span>
      <icon-down class="team-arrow" />
    </Button>
  </Dropdown>
</template>

<script setup lang="ts">
import { computed, h, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';
import { App, Button, Dropdown, Tag } from 'antdv-next';
import { IconCheck } from '@arco-design/web-vue/es/icon';
import { useUserStore, useTeamStore } from '@/store';
import useDataStore from '@/store/modules/nav';
import { getTeamList } from '@/api/MyApi/team';
import { Team } from '@/types/domain/Team';

const route = useRoute();
const router = useRouter();
const { t } = useI18n();
const { message } = App.useApp();
const userStore = useUserStore();
const teamStore = useTeamStore();
const dataStore = useDataStore();

const visible = computed(() => route.path.startsWith('/team') && userStore.role !== 'super_admin');

const teamList = ref<Team[]>([]);
const loading = ref(false);

const currentTeamName = computed(() => {
  if (teamStore.teamName) return teamStore.teamName;
  const current = teamList.value.find((team) => team.id === teamStore.teamId);
  return current?.teamName || t('components.teamSwitcher.selectTeam');
});

const isManagedTeam = (team: Team) => {
  if (userStore.role === 'super_admin') return true;
  return team.manageable === true;
};

const managedTeams = computed(() => teamList.value.filter((team) => isManagedTeam(team)));
const joinedTeams = computed(() => teamList.value.filter((team) => !isManagedTeam(team)));

const buildTeamItem = (team: Team) => {
  const active = team.id === teamStore.teamId;
  return {
    key: String(team.id),
    label: h('span', {style: 'display: inline-flex; align-items: center; gap: 6px; max-width: 220px;'}, [
      active ? h(IconCheck, {style: 'color: #1677ff; flex-shrink: 0;'}) : null,
      h('span', {
        style: 'max-width: 160px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;'
          + (active ? ' color: #1677ff; font-weight: 500;' : ''),
      }, team.teamName),
      isManagedTeam(team)
        ? h(Tag, {color: 'blue'}, () => t('components.teamSwitcher.managedTag'))
        : null,
    ]),
  };
};

const menuItems = computed(() => {
  const items: any[] = [];
  if (managedTeams.value.length) {
    items.push({
      type: 'group',
      key: 'managed',
      label: t('components.teamSwitcher.managedTeams'),
      children: managedTeams.value.map(buildTeamItem),
    });
  }
  if (joinedTeams.value.length) {
    items.push({
      type: 'group',
      key: 'joined',
      label: t('components.teamSwitcher.joinedTeams'),
      children: joinedTeams.value.map(buildTeamItem),
    });
  }
  if (!teamList.value.length && !loading.value) {
    items.push({key: '__empty', disabled: true, label: t('components.teamSwitcher.empty')});
  }
  return items;
});

const loadTeams = async () => {
  if (!visible.value) return;
  loading.value = true;
  try {
    const { data } = await getTeamList();
    teamList.value = data || [];
  } catch (e) {
    console.error('加载团队列表失败', e);
  } finally {
    loading.value = false;
  }
};

const handleMenuClick = async ({ key }: { key: string }) => {
  if (key === '__empty') return;
  const teamId = Number(key);
  const team = teamList.value.find((item) => item.id === teamId);
  if (!team) return;
  if (team.status === 0) {
    message.warning(t('components.teamSwitcher.disabledWarning'));
    return;
  }
  await teamStore.setTeam(String(teamId), team.teamName || '');
  await dataStore.fetchData();
  // 保持在当前路由，由页面自身的 watcher 或重新加载来刷新数据
  router.replace({ path: route.path, query: { ...route.query } });
};

onMounted(() => {
  loadTeams();
});
</script>

<style scoped lang="less">
.team-switcher-trigger {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #1d2129;

  .team-name {
    max-width: 120px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .team-arrow {
    font-size: 12px;
    color: #86909c;
  }
}

.team-group-title {
  padding: 6px 12px;
  font-size: 12px;
  color: #86909c;
}

.team-option-row {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  max-width: 220px;
}

.team-option-check {
  color: #1677ff;
  flex-shrink: 0;
}

.team-option-name {
  max-width: 160px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
