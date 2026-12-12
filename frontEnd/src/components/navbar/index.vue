<template>
  <div class="navbar">
    <div class="left-side">
      <Space>
        <img
            alt="logo"
            src="@/assets/logo.png"
            :style="{ height: '32px' }"
        />
        <TypographyTitle
            :level="5"
            :style="{ margin: 0, fontSize: '16px' }"
        >
          Moka Test
        </TypographyTitle>

        <icon-menu-fold
            v-if="!topMenu && appStore.device === 'mobile'"
            style="font-size: 22px; cursor: pointer"
            @click="toggleDrawerMenu"
        />
      </Space>
    </div>
    <div class="center-side">
      <Menu v-if="topMenu && !workspaceEnabled && !route.path.startsWith('/user/')"/>
    </div>
    <ul class="right-side">
      <li v-if="hasEnvEntryPermission">
        <Tooltip :title="$t('components.navbar.envManagement')">
          <Button
              class="nav-btn"
              shape="circle"
              @click="envConfigVisible = true"
          >
            <template #icon>
              <icon-cloud/>
            </template>
          </Button>
        </Tooltip>
      </li>
      <li>
        <Dropdown :trigger="['click']" :menu="localeMenu" @menu-click="onLocaleMenuClick">
          <Tooltip :title="$t('settings.language')">
            <Button class="nav-btn" shape="circle">
              <template #icon>
                <icon-language/>
              </template>
            </Button>
          </Tooltip>
        </Dropdown>
      </li>
      <li>
        <Tooltip
            :title="
            theme === 'light'
              ? $t('settings.navbar.theme.toDark')
              : $t('settings.navbar.theme.toLight')
          "
        >
          <Button
              class="nav-btn"
              shape="circle"
              @click="handleToggleTheme"
          >
            <template #icon>
              <icon-moon-fill v-if="theme === 'dark'"/>
              <icon-sun-fill v-else/>
            </template>
          </Button>
        </Tooltip>
      </li>
      <li>
        <Popover
            trigger="click"
            :open="messagePopoverVisible"
            placement="bottomRight"
            :arrow="false"
            :styles="{ content: { padding: 0, width: '480px' } }"
            @open-change="messagePopoverVisible = $event"
        >
          <Tooltip :title="$t('settings.navbar.alerts')">
            <div class="message-box-trigger">
              <Badge :count="unreadCount" :dot="unreadCount > 0">
                <Button class="nav-btn" shape="circle">
                  <template #icon>
                    <icon-notification/>
                  </template>
                </Button>
              </Badge>
            </div>
          </Tooltip>
          <template #content>
            <message-box/>
          </template>
        </Popover>
      </li>
      <li>
        <Tooltip
            :title="
            isFullscreen
              ? $t('settings.navbar.screen.toExit')
              : $t('settings.navbar.screen.toFull')
          "
        >
          <Button
              class="nav-btn"
              shape="circle"
              @click="toggleFullScreen"
          >
            <template #icon>
              <icon-fullscreen-exit v-if="isFullscreen"/>
              <icon-fullscreen v-else/>
            </template>
          </Button>
        </Tooltip>
      </li>
      <li>
        <Tooltip :title="$t('components.navbar.recorderPlugin')">
          <Button
              class="nav-btn"
              shape="circle"
              @click="recorderModalVisible = true"
          >
            <template #icon>
              <icon-video-camera/>
            </template>
          </Button>
        </Tooltip>
      </li>
      <li>
        <Dropdown :trigger="['click']" :menu="userMenu" @menu-click="onUserMenuClick">
          <div class="user-trigger">
            <span class="user-name">{{ displayName }}</span>
            <Avatar :size="32" :src="avatar">
              <icon-user/>
            </Avatar>
          </div>
        </Dropdown>
      </li>
    </ul>

    <!-- 环境管理弹窗（导航栏全局入口） -->
    <EvnConfig v-model="envConfigVisible" :team-id="teamStore.getTeamId ?? undefined"></EvnConfig>

    <!-- 录制插件获取弹窗 -->
    <RecorderGuideModal v-model:visible="recorderModalVisible"/>
  </div>
</template>

<script lang="ts" setup>
import {computed, h, inject, onMounted, onUnmounted, ref, watch} from 'vue';
import {App, Avatar, Badge, Button, Dropdown, Popover, Space, Tooltip, TypographyTitle} from 'antdv-next';
import {IconCheck, IconExport, IconUser} from '@arco-design/web-vue/es/icon';
import {useDark, useFullscreen, useToggle} from '@vueuse/core';
import {useAppStore, usePermissionStore, useProjectStore, useUserStore, useWorkspaceStore} from '@/store';
import {LOCALE_OPTIONS} from '@/locale';
import useLocale from '@/hooks/locale';
import useUser from '@/hooks/user';
import Menu from '@/components/menu/index.vue';
import {useRoute, useRouter} from "vue-router";
import useTeamStore from "@/store/modules/team";
import useDataStore from "@/store/modules/nav";
import {useI18n} from 'vue-i18n';
import MessageBox from '@/components/message-box/index.vue'
import EvnConfig from '@/components/env-config/index.vue'
import RecorderGuideModal from '@/components/recorder-guide/RecorderGuideModal.vue'
import usePermission from '@/hooks/permission';
import { getUnreadCount } from '@/api/message';

const {message} = App.useApp();
const {t} = useI18n();
const router = useRouter();
const route = useRoute();
const appStore = useAppStore();
const userStore = useUserStore();
const workspaceStore = useWorkspaceStore();
const {logout} = useUser();
const {changeLocale, currentLocale} = useLocale();
const {isFullscreen, toggle: toggleFullScreen} = useFullscreen();
const locales = [...LOCALE_OPTIONS];

const workspaceEnabled = computed(() => workspaceStore.hasTabs && !route.path.startsWith('/team'));
const isSuperAdmin = computed(() => userStore.role === 'super_admin');

// 根据当前布局选择正确的用户页面路由
const inTeamLayout = computed(() => route.path.startsWith('/team'));
const goToUserSetting = () => {
  router.push(inTeamLayout.value ? '/team/userSetting' : '/user/setting');
};

const avatar = computed(() => {
  return userStore.avatar;
});
const displayName = computed(() => {
  return userStore.nickname || userStore.username || t('components.navbar.unknownUser');
});
const theme = computed(() => {
  return appStore.theme;
});
const topMenu = computed(() => appStore.topMenu && appStore.menu);
const isDark = useDark({
  selector: 'body',
  attribute: 'arco-theme',
  valueDark: 'dark',
  valueLight: 'light',
  storageKey: 'arco-theme',
  onChanged(dark: boolean) {
    // overridden default behavior
    appStore.toggleTheme(dark);
  },
});

const toggleTheme = useToggle(isDark);
const handleToggleTheme = () => {
  toggleTheme();
};
const setVisible = () => {
  appStore.updateSettings({globalSettings: true});
};
const handleLogout = () => {
  logout();
};
const toggleDrawerMenu = inject('toggleDrawerMenu') as () => void;

const permissionStore = usePermissionStore();
const projectStore = useProjectStore();
const teamStore = useTeamStore();

const dataStore = useDataStore();
const hasProjects = computed(() => dataStore.data && dataStore.data.length > 0);

const unreadCount = ref(0);
let unreadPollTimer: any = null;
const messagePopoverVisible = ref(false);

// 环境管理入口：与 ApiDebugForm 同一口径（查看环境或查看全局变量即可打开，弹窗内编辑由 update 权限自控）
const permission = usePermission();
const hasEnvEntryPermission = computed(() =>
    permission.hasPermission('auto:env:view') || permission.hasPermission('auto:globalvar:view'));
const envConfigVisible = ref(false);

// 录制插件弹窗
const recorderModalVisible = ref(false);

const localeMenu = computed(() => ({
  items: locales.map((item) => ({
    key: item.value,
    label: item.label,
    icon: item.value === currentLocale.value ? h(IconCheck) : undefined,
  })),
}));

const onLocaleMenuClick = (info: {key: string | number}) => {
  changeLocale(String(info.key));
};

const userMenu = computed(() => ({
  items: [
    {key: 'userCenter', icon: h(IconUser), label: t('messageBox.userCenter')},
    {key: 'logout', icon: h(IconExport), label: t('messageBox.logout')},
  ],
}));

const onUserMenuClick = (info: {key: string | number}) => {
  if (info.key === 'userCenter') goToUserSetting();
  else if (info.key === 'logout') handleLogout();
};

const fetchUnreadCount = async () => {
  try {
    const res: any = await getUnreadCount();
    if (res.status === 200 || res.code === 200) {
      unreadCount.value = res.data || 0;
    }
  } catch (e) {
    // 静默失败，不影晌导航栏
  }
};

onMounted(async () => {
  await dataStore.fetchData();
  // 有项目但未选择时才提示
  if (hasProjects.value && !projectStore.projectId) {
    message.warning({
      content: t('components.navbar.selectProject'),
      duration: 1,
    });
    router.push({
      name: 'ProjectInfo'
    });
  }
  // 拉取未读消息数并启动轮询
  fetchUnreadCount();
  unreadPollTimer = setInterval(fetchUnreadCount, 30000);
  window.addEventListener('message-read', fetchUnreadCount);
  window.addEventListener('close-message-popover', () => {
    messagePopoverVisible.value = false;
  });
});

onUnmounted(() => {
  if (unreadPollTimer) {
    clearInterval(unreadPollTimer);
  }
  window.removeEventListener('message-read', fetchUnreadCount);
  window.removeEventListener('close-message-popover', () => {
    messagePopoverVisible.value = false;
  });
});


const handleProjectChange = (projectId: string | number) => {
  const pid = Number(projectId);
  // 同时写入 id 和 name，避免只更新 id 导致 projectName 残留上一个项目（pinia 项目信息不一致）
  const proj = dataStore.data.find((p: any) => p.id === pid);
  projectStore.setProject(pid, proj?.projectName || '');
  // 跳转项目概览页
  router.push({
    name: 'ProjectInfo'
  })
}

watch(
    () => teamStore.getTeamId,
    async (newTeamId, oldTeamId) => {
      if (newTeamId) {
        await dataStore.fetchData();
        if (hasProjects.value) {
          // 仅当「当前未选项目」或「所选项目不属于当前团队」时才默认选第一个；
          // 否则保留用户已进入/已选择的项目，避免被强制重置（进入项目后被改、刷新后跳回第一个）
          const currentPid = projectStore.projectId;
          const stillValid =
              currentPid != null && dataStore.data.some((p: any) => p.id === currentPid);
          if (!stillValid) {
            const firstProject = dataStore.data[0] as any;
            projectStore.setProject(firstProject?.id, firstProject?.projectName);
          }
        } else {
          // 无项目时清空当前选中
          projectStore.clearProject();
        }
        // 有项目但未选择时才提示
        if (hasProjects.value && !projectStore.projectId) {
          message.warning({
            content: t('components.navbar.selectProject'),
            duration: 1,
          });
          router.push({
            name: 'ProjectInfo'
          });
        }
      }
    },
    {immediate: true, deep: true} // 立即执行一次
);


</script>

<style scoped lang="less">
.navbar {
  display: flex;
  justify-content: space-between;
  height: 100%;
  background-color: var(--color-bg-2);
  border-bottom: 1px solid var(--color-border);
}

.left-side {
  display: flex;
  align-items: center;
  padding-left: 16px;
}

.center-side {
  flex: 1;
}

.right-side {
  display: flex;
  padding-right: 16px;
  list-style: none;

  li {
    display: flex;
    align-items: center;
    padding: 0 10px;
  }

  a {
    color: var(--color-text-1);
    text-decoration: none;
  }

  .nav-btn {
    border-color: rgb(var(--gray-2));
    color: rgb(var(--gray-8));
    font-size: 16px;
  }

  .user-trigger {
    display: flex;
    align-items: center;
    gap: 8px;
    cursor: pointer;
  }

  .user-name {
    font-size: 14px;
    color: var(--color-text-1);
    max-width: 100px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

</style>
