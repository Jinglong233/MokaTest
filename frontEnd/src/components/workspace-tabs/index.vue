<template>
  <div v-if="workspaceStore.hasTabs" class="workspace-tabs">
    <Tabs
      :active-key="workspaceStore.activeTabId"
      type="editable-card"
      hide-add
      @change="handleSwitchTab"
      @edit="handleEditTab"
    >
      <TabPane
        v-for="tab in workspaceStore.tabs"
        :key="tab.id"
        :tab="tab.title"
        :closable="true"
      />
    </Tabs>
  </div>
</template>

<script lang="ts" setup>
import {Tabs, TabPane} from 'antdv-next';
import {useRouter} from 'vue-router';
import {useWorkspaceStore, useProjectStore} from '@/store';
import useTeamStore from '@/store/modules/team';
import useDataStore from '@/store/modules/nav';

const workspaceStore = useWorkspaceStore();
const projectStore = useProjectStore();
const teamStore = useTeamStore();
const dataStore = useDataStore();
const router = useRouter();

// 关闭全部页签 / 新建工作区时的返回入口统一回到团队工作台
const backRouteName = 'TeamWorkspace';

/**
 * 同步当前激活 tab 的团队/项目到全局 store，保持旧代码兼容
 */
async function syncActiveTabContext() {
  const tab = workspaceStore.activeTab;
  if (!tab) return;
  teamStore.setTeam(String(tab.teamId), tab.teamName || '');
  await dataStore.fetchData();
  if (tab.activeProjectId) {
    const project = dataStore.data.find((p: any) => p.id === tab.activeProjectId);
    projectStore.setProject(tab.activeProjectId, project?.projectName || tab.projectName || '');
  } else {
    projectStore.clearProject();
  }
}

const handleSwitchTab = async (tabId: string | number) => {
  const switched = workspaceStore.switchTab(String(tabId));
  if (!switched) return;
  await syncActiveTabContext();
  if (switched.savedRoute?.name) {
    router.push({
      name: switched.savedRoute.name,
      query: switched.savedRoute.query,
    });
  } else {
    router.push({name: 'ProjectInfo'});
  }
};

const handleEditTab = (targetKey: unknown, action: 'add' | 'remove') => {
  if (action === 'remove') handleCloseTab(targetKey as string | number);
};

const handleCloseTab = async (tabId: string | number) => {
  const nextId = workspaceStore.closeTab(String(tabId));
  if (!nextId) {
    projectStore.clearProject();
    // 返回团队工作台，保留当前团队上下文
    router.push({name: backRouteName});
    return;
  }
  await syncActiveTabContext();
  const nextTab = workspaceStore.activeTab;
  if (nextTab?.savedRoute?.name) {
    router.push({
      name: nextTab.savedRoute.name,
      query: nextTab.savedRoute.query,
    });
  } else {
    router.push({name: 'ProjectInfo'});
  }
};
</script>

<style scoped lang="less">
.workspace-tabs {
  background-color: var(--color-bg-2);
  padding: 0 12px 0 0;

  :deep(.ant-tabs-nav) {
    margin-bottom: 0;
  }

  :deep(.ant-tabs-tab) {
    user-select: none;
    height: 32px;
    padding: 4px 16px;
    font-size: 13px;
  }

  :deep(.ant-tabs-content-holder) {
    display: none;
  }
}
</style>
