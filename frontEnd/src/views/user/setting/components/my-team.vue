<template>
  <LoadError v-if="loadError" @retry="loadTeams"/>
  <n-spin v-else :show="loading" style="width: 100%">
    <n-list :bordered="false" hoverable clickable>
      <n-list-item
          v-for="team in teamList"
          :key="team.id"
          class="team-item"
          @click="enterTeam(team)"
      >
        <template #prefix>
          <n-avatar round :style="{ backgroundColor: 'rgb(var(--primary-6))' }">
            {{ (team.teamName || '').slice(0, 1) }}
          </n-avatar>
        </template>
        <n-space :size="6" align="center">
          {{ team.teamName }}
          <n-tag v-if="userStore.userInfo.id == team.createUserId" type="success" size="small">
            拥有者
          </n-tag>
        </n-space>
        <div class="team-desc">共 {{ team.teamNumber }} 人</div>
        <template #suffix>
          <n-icon :component="ChevronForwardOutline"/>
        </template>
      </n-list-item>
      <template #empty>
        <n-empty description="暂无团队"/>
      </template>
    </n-list>
  </n-spin>
</template>

<script lang="ts" setup>

import {onMounted, ref} from "vue";
import {useRouter} from "vue-router";
import {getTeamList} from "@/api/MyApi/team";
import {useUserStore} from "@/store";
import useTeamStore from "@/store/modules/team";
import useDataStore from "@/store/modules/nav";
import useLoadState from "@/hooks/useLoadState";
import LoadError from "@/components/load-error/index.vue";
import {ChevronForwardOutline} from '@vicons/ionicons5';

const router = useRouter();
const teamList = ref<any[]>([]);
const {loading, loadError, track} = useLoadState();
const userStore = useUserStore();
const teamStore = useTeamStore();
const dataStore = useDataStore();

const loadTeams = async () => {
  const res: any = await track(getTeamList());
  teamList.value = res?.data || [];
};

// 点击团队：切换上下文并进入团队工作台
const enterTeam = async (team: any) => {
  if (!team?.id) return;
  await teamStore.setTeam(String(team.id), team.teamName || '');
  await dataStore.fetchData();
  router.push('/team/workspace');
};

onMounted(loadTeams);
</script>

<style scoped lang="less">
.team-item {
  cursor: pointer;
  border-radius: 8px;

  &:hover,
  &:focus-within {
    background: var(--color-fill-2);
  }
}

.team-desc {
  font-size: 12px;
  color: var(--color-text-3);
  margin-top: 2px;
}
</style>
