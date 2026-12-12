<template>
  <div class="setting-page">
    <div class="user-panel-row">
      <UserPanel/>
    </div>
    <div class="tabs-row">
      <Tabs v-model:active-key="activeKey" class="setting-tabs">
        <TabPane key="1" tab="基础信息">
          <BasicInformation v-if="userInfo!=null" :user-info="userInfo" @refresh-user-info="resetUserInfo"/>
        </TabPane>
        <TabPane key="2" tab="安全设置">
          <SecuritySettings/>
        </TabPane>
        <TabPane key="3" tab="我的项目">
          <MyProject/>
        </TabPane>
        <TabPane key="4" tab="我的团队">
          <MyTeam/>
        </TabPane>
        <TabPane key="5" tab="最新消息">
          <LatestNotification/>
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
import {TabPane, Tabs} from 'antdv-next';
import {useUserStore} from '@/store';
import type {UserState} from '@/store/modules/user/types';
import {cloneDeep} from 'lodash-es'
import UserPanel from "@/views/user/setting/components/user-panel.vue";
import SecuritySettings from "@/views/user/setting/components/security-settings.vue";
import BasicInformation from "@/views/user/setting/components/basic-information.vue";
import MyProject from "@/views/user/setting/components/my-project.vue";
import MyTeam from "@/views/user/setting/components/my-team.vue";
import LatestNotification from "@/views/user/setting/components/latest-notification.vue";


const userStore = useUserStore();
const userInfo = ref<UserState | null>(null);
const activeKey = ref('1');

onMounted(async () => {
  await resetUserInfo();
});

const resetUserInfo = async () => {
  await userStore.info(); // 从后端获取最新用户信息并存入 store
  // 深拷贝一份，避免与 store 共享引用
  userInfo.value = cloneDeep(userStore.userInfo);
};

</script>

<style scoped lang="less">
.setting-page {
  padding: 8px 20px 20px;
  display: flex;
  flex-direction: column;
  height: var(--page-container-height, calc(100vh - 60px));
}

.user-panel-row {
  flex: 0 0 auto;
  margin-bottom: 16px;
}

.tabs-row {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.setting-tabs {
  height: 100%;
  padding: 20px 0 0 20px;
  background-color: var(--color-bg-2);
  border-radius: 4px;
}

.setting-tabs :deep(.ant-tabs-content-holder) {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  scrollbar-width: thin;
  scrollbar-color: var(--color-text-4) transparent;
  padding-right: 20px;
}

.setting-tabs :deep(.ant-tabs-content),
.setting-tabs :deep(.ant-tabs-tabpane) {
  height: 100%;
}

:deep(.section-title) {
  margin-top: 0;
  margin-bottom: 16px;
  font-size: 14px;
}
</style>
