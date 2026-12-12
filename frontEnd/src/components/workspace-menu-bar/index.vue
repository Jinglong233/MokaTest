<template>
  <div v-if="workspaceStore.hasTabs" class="workspace-menu-bar">
    <Space class="workspace-context" size="middle">
      <div class="team-name">
        <icon-apps />
        <span>{{ workspaceStore.activeTab?.teamName || $t('components.workspaceMenuBar.currentTeam') }}</span>
      </div>
      <Divider type="vertical" />
      <Select
        :style="{width:'280px'}"
        :value="workspaceStore.activeProjectId"
        :placeholder="hasProjects ? $t('components.navbar.selectProject') : $t('components.noProject.title')"
        :disabled="!hasProjects"
        @change="handleProjectChange"
        @dropdown-visible-change="handleDropdownVisibleChange"
      >
        <template #prefix>
          {{ hasProjects ? $t('components.workspaceMenuBar.projectPrefix') : $t('components.noProject.title') }}
        </template>
        <SelectOption
          v-for="project in dataStore.data"
          :key="project.id"
          :value="project.id"
        >
          <div class="project-option">
            <span class="project-option-name">{{ project.projectName }}</span>
            <Tag
              v-if="project.myRoleName"
              :color="myRoleTagColor(project.myRoleCode)"
            >{{ project.myRoleName }}</Tag>
          </div>
        </SelectOption>
      </Select>
    </Space>

    <div class="workspace-menu">
      <Menu mode="horizontal" />
    </div>
  </div>
</template>

<script lang="ts" setup>
import {computed, onMounted} from 'vue';
import {useRouter} from 'vue-router';
import {App, Divider, Select, SelectOption, Space, Tag} from 'antdv-next';
import {useI18n} from 'vue-i18n';
import {useWorkspaceStore, useProjectStore} from '@/store';
import useDataStore from '@/store/modules/nav';
import Menu from '@/components/menu/index.vue';

const {t} = useI18n();
const {message} = App.useApp();

const workspaceStore = useWorkspaceStore();
const projectStore = useProjectStore();
const dataStore = useDataStore();
const router = useRouter();

const hasProjects = computed(() => dataStore.data && dataStore.data.length > 0);

// 项目角色标签颜色（与项目列表页一致）
const myRoleTagColor = (code?: string) => {
  switch (code) {
    case 'project_admin':
      return 'red';
    case 'team_admin':
      return 'purple';
    case 'super_admin':
      return 'red';
    case 'creator':
      return 'orange';
    default:
      return 'blue';
  }
};

// 下拉展开时实时刷新项目列表（含当前用户在每个项目的角色），保证角色变更后立即生效
const handleDropdownVisibleChange = async (visible: boolean) => {
  if (!visible) return;
  try {
    await dataStore.fetchData();
  } catch (e) {
    // 刷新失败不影响下拉使用（沿用现有数据）
  }
};

const handleProjectChange = (projectId: string | number) => {
  const pid = Number(projectId);
  const project = dataStore.data.find((p) => p.id === pid);
  workspaceStore.updateActiveProject(pid, project?.projectName);
  projectStore.setProject(pid, project?.projectName || '');
  // 切换项目后跳转到项目概览，保持菜单状态清晰
  router.push({name: 'ProjectInfo'});
};

onMounted(async () => {
  // 从持久化恢复时，若项目列表为空则重新拉取
  if (workspaceStore.activeTabId && dataStore.data.length === 0) {
    try {
      await dataStore.fetchData();
    } catch (e) {
      message.warning(t('components.workspaceMenuBar.loadProjectsFailed'));
    }
  }
});
</script>

<style scoped lang="less">
.project-option {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  width: 100%;

  .project-option-name {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

.workspace-menu-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 48px;
  padding: 0 12px;
  background-color: #fff;
  border-bottom: 1px solid #e5e6eb;

  .workspace-context {
    flex-shrink: 0;
    display: flex;
    align-items: center;
    width: 420px;
    max-width: 420px;

    .team-name {
      display: flex;
      align-items: center;
      gap: 8px;
      width: 120px;
      max-width: 120px;
      font-weight: 500;
      color: #1d2129;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;

      span {
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
      }
    }
  }

  .workspace-menu {
    flex: 1;
    min-width: 0;
    height: 48px;
    min-height: 48px;
    max-height: 48px;
    overflow: hidden;
    display: flex;
    justify-content: flex-end;

    :deep(.ant-menu-horizontal) {
      height: 48px;
      min-height: 48px;
      max-height: 48px;
      border-bottom: none;
      overflow: hidden;
      white-space: nowrap;
      transition: none;
    }

    :deep(.ant-menu-item),
    :deep(.ant-menu-submenu-title) {
      height: 48px;
      line-height: 48px;
      padding: 0 12px;
      transition: none;
    }

    :deep(.ant-menu-item-selected::after) {
      transition: none !important;
    }
  }
}
</style>
