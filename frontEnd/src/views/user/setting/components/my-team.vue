<template>
  <LoadError v-if="loadError" @retry="loadTeams"/>
  <Spin v-else :spinning="loading" style="width: 100%">
    <div class="team-list">
      <div
          v-for="team in teamList"
          :key="team.id"
          class="team-item"
          @click="enterTeam(team)"
      >
        <Avatar shape="circle" class="team-avatar">
          {{ (team.teamName || '').slice(0, 1) }}
        </Avatar>
        <div class="team-main">
          <div class="team-name">
            {{ team.teamName }}
            <Tag v-if="userStore.userInfo.id == team.createUserId" color="success" :bordered="false">
              拥有者
            </Tag>
          </div>
          <div class="team-desc">共 {{ team.teamNumber }} 人</div>
        </div>
        <ChevronForwardOutline class="team-arrow"/>
      </div>
      <Empty v-if="!loading && teamList.length === 0" description="暂无团队"/>
    </div>
  </Spin>
</template>

<script lang="ts" setup>

import {onMounted, ref} from "vue";
import {useRouter} from "vue-router";
import {Avatar, Empty, Spin, Tag} from "antdv-next";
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
.team-list {
  width: 100%;
}

.team-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 16px 12px 0;
  cursor: pointer;
  border-radius: 8px;

  & + .team-item {
    border-top: 1px solid var(--color-border-2);
  }

  &:hover,
  &:focus-within {
    background: var(--color-fill-2);
  }
}

.team-avatar {
  flex: 0 0 auto;
  background: rgb(var(--primary-6));
}

.team-main {
  flex: 1;
  min-width: 0;
}

.team-name {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--color-text-1);
}

.team-desc {
  font-size: 12px;
  color: var(--color-text-3);
  margin-top: 2px;
}

.team-arrow {
  flex: 0 0 auto;
  color: var(--color-text-3);
  width: 16px;
  height: 16px;
}
</style>
