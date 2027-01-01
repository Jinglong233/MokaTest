<template>
  <div class="setting-page">
    <div class="setting-header">
      <h2 class="setting-title">个人中心</h2>
      <span class="setting-subtitle">管理个人资料、账号安全与团队项目信息</span>
    </div>

    <div class="tabs-row">
      <Tabs v-model:active-key="activeKey" class="setting-tabs">
        <TabPane key="profile" tab="个人资料">
          <div class="profile-pane">
            <UserPanel/>
            <div class="pane-section-title">编辑资料</div>
            <BasicInformation v-if="userInfo != null" :user-info="userInfo" @refresh-user-info="resetUserInfo"/>
          </div>
        </TabPane>
        <TabPane key="security" tab="账号安全">
          <div class="security-pane">
            <SecuritySettings/>
          </div>
        </TabPane>
        <TabPane key="resource" tab="团队与项目">
          <div class="resource-pane">
            <div class="resource-switch">
              <RadioGroup v-model:value="resourceType" size="small">
                <RadioButton value="team">我的团队</RadioButton>
                <RadioButton value="project">我的项目</RadioButton>
              </RadioGroup>
            </div>
            <MyTeam v-if="resourceType === 'team'"/>
            <MyProject v-else/>
          </div>
        </TabPane>
      </Tabs>
    </div>
  </div>
</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'Setting' };
</script>

<script lang="ts" setup>
import {ref, onMounted} from 'vue';
import {RadioButton, RadioGroup, TabPane, Tabs} from 'antdv-next';
import {useUserStore} from '@/store';
import type {UserState} from '@/store/modules/user/types';
import {cloneDeep} from 'lodash-es';
import UserPanel from "@/views/user/setting/components/user-panel.vue";
import SecuritySettings from "@/views/user/setting/components/security-settings.vue";
import BasicInformation from "@/views/user/setting/components/basic-information.vue";
import MyProject from "@/views/user/setting/components/my-project.vue";
import MyTeam from "@/views/user/setting/components/my-team.vue";

const userStore = useUserStore();
const userInfo = ref<UserState | null>(null);
const activeKey = ref('profile');
const resourceType = ref<'team' | 'project'>('team');

onMounted(async () => {
  await resetUserInfo();
});

const resetUserInfo = async () => {
  await userStore.info();
  userInfo.value = cloneDeep(userStore.userInfo);
};
</script>

<style scoped lang="less">
.setting-page {
  width: 100%;
  height: auto;
  min-height: 0;
  flex: 1;
  box-sizing: border-box;
  padding: 12px 20px 20px;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.setting-header {
  flex-shrink: 0;
  display: flex;
  align-items: baseline;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.setting-title {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
  color: var(--color-text-1);
}

.setting-subtitle {
  font-size: 13px;
  color: var(--color-text-3);
}

.tabs-row {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.setting-tabs {
  flex: 1;
  height: 100%;
  min-height: 0;
  padding: 0 20px 16px;
  background-color: var(--ant-color-bg-container, var(--color-bg-2));
  border: 1px solid var(--ant-color-border-secondary, var(--color-border-2));
  border-radius: 12px;
  box-shadow: 0 2px 6px rgba(15, 23, 42, 0.04), 0 8px 24px rgba(15, 23, 42, 0.05);
}

.setting-tabs :deep(.ant-tabs-nav) {
  flex-shrink: 0;
  margin-bottom: 12px;
}

.setting-tabs :deep(.ant-tabs-content-holder),
.setting-tabs :deep(.ant-tabs-body-holder) {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  scrollbar-width: thin;
  scrollbar-color: var(--color-text-4) transparent;
}

.setting-tabs :deep(.ant-tabs-content) {
  height: auto;
}

.profile-pane,
.security-pane,
.resource-pane {
  max-width: 920px;
  padding: 4px 0 12px;
}

.pane-section-title {
  margin: 20px 0 16px;
  padding-top: 16px;
  border-top: 1px solid var(--color-border-2);
  font-size: 14px;
  font-weight: 600;
  color: var(--color-text-1);
}

.resource-switch {
  margin-bottom: 16px;
}

:deep(.section-title) {
  margin-top: 0;
  margin-bottom: 16px;
  font-size: 14px;
}
</style>
