<template>
  <div class="team-shell">
  <div class="navbar">
    <div class="left-side">
      <Space align="center">
        <img
            alt="logo"
            src="@/assets/logo.png"
            :style="{ height: '32px' }"
        />
        <TypographyTitle
            :level="5"
            :style="{ margin: 0, fontSize: '18px' }"
        >
          Moka Test
        </TypographyTitle>
      </Space>
    </div>
    <ul class="right-side">
      <li>
        <Dropdown :trigger="['click']" :menu="localeMenu">
          <Tooltip title="语言">
            <Button
                class="nav-btn"
                shape="circle"
                aria-label="切换语言"
            >
              <template #icon>
                <LanguageOutline class="tm-icon"/>
              </template>
            </Button>
          </Tooltip>
        </Dropdown>
      </li>
      <li>
        <Tooltip
            :title="theme === 'light' ? '点击切换为暗黑模式' : '点击切换为亮色模式'"
        >
          <Button
              class="nav-btn"
              shape="circle"
              @click="handleToggleTheme"
          >
            <template #icon>
              <MoonOutline v-if="theme === 'dark'" class="tm-icon"/>
              <SunnyOutline v-else class="tm-icon"/>
            </template>
          </Button>
        </Tooltip>
      </li>
      <li>
        <Dropdown :trigger="['click']" :menu="userMenu">
          <div class="user-trigger">
            <span class="user-name">{{ displayName }}</span>
            <Avatar
                :size="32"
                :src="avatar"
                :style="{ cursor: 'pointer' }"
            >
              <template #icon>
                <PersonOutline class="tm-icon"/>
              </template>
            </Avatar>
          </div>
        </Dropdown>
      </li>
    </ul>
  </div>
  <Layout class="layout-demo" :class="{ 'transparent-content': isTransparentContentPage }">
    <LayoutSider theme="light" :trigger="null" collapsible>
      <div class="logo"/>
      <Menu mode="inline" :selected-keys="[selectedKey]">
        <template v-if="isSuperAdmin">
          <MenuItem key="overview">
            <template #icon>
              <GridOutline class="tm-icon"/>
            </template>
            <router-link to="/team/overview">平台总览</router-link>
          </MenuItem>
          <MenuItem key="userManager">
            <template #icon>
              <PersonOutline class="tm-icon"/>
            </template>
            <router-link to="/team/userManager">用户管理</router-link>
          </MenuItem>
          <MenuItem key="roleManager">
            <template #icon>
              <LockClosedOutline class="tm-icon"/>
            </template>
            <router-link to="/team/roleManager">权限模板</router-link>
          </MenuItem>
          <MenuItem key="operationLog">
            <template #icon>
              <TimeOutline class="tm-icon"/>
            </template>
            <router-link to="/team/operationLog">操作日志</router-link>
          </MenuItem>
          <MenuItem key="loginLog">
            <template #icon>
              <ShieldCheckmarkOutline class="tm-icon"/>
            </template>
            <router-link to="/team/loginLog">登录日志</router-link>
          </MenuItem>
          <MenuDivider/>
          <SubMenu key="personal">
            <template #icon>
              <PersonOutline class="tm-icon"/>
            </template>
            <template #title>
              个人中心
            </template>
            <MenuItem key="userSetting">
              <router-link to="/team/userSetting">个人设置</router-link>
            </MenuItem>
          </SubMenu>
        </template>
        <template v-else>
          <MenuItem key="workspace">
            <template #icon>
              <AppsOutline class="tm-icon"/>
            </template>
            <router-link to="/team/workspace">我的团队</router-link>
          </MenuItem>
          <MenuDivider/>
          <SubMenu key="personal">
            <template #icon>
              <PersonOutline class="tm-icon"/>
            </template>
            <template #title>
              个人中心
            </template>
            <MenuItem key="userSetting">
              <router-link to="/team/userSetting">个人设置</router-link>
            </MenuItem>
          </SubMenu>
        </template>
      </Menu>
    </LayoutSider>
    <LayoutContent>
      <div class="layout-page">
        <router-view/>
      </div>
    </LayoutContent>
  </Layout>
  </div>
</template>

<script setup lang="ts">
import { computed, h, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useDark, useToggle } from '@vueuse/core';
import {
  App,
  Avatar,
  Button,
  Dropdown,
  Layout,
  LayoutContent,
  LayoutSider,
  Menu,
  MenuDivider,
  MenuItem,
  Space,
  SubMenu,
  Tooltip,
  TypographyTitle,
} from 'antdv-next';
import {
  AppsOutline,
  CheckmarkOutline,
  GridOutline,
  LanguageOutline,
  LockClosedOutline,
  LogOutOutline,
  MoonOutline,
  PersonOutline,
  SettingsOutline,
  ShieldCheckmarkOutline,
  SunnyOutline,
  TimeOutline,
} from '@vicons/ionicons5';
import { useAppStore, useUserStore } from '@/store';
import { LOCALE_OPTIONS } from '@/locale';
import useLocale from '@/hooks/locale';
import useUser from '@/hooks/user';

const appStore = useAppStore();
const userStore = useUserStore();
const { logout } = useUser();
const { changeLocale, currentLocale } = useLocale();
const locales = [...LOCALE_OPTIONS];
const avatar = computed(() => {
  return userStore.avatar;
});
const displayName = computed(() => userStore.nickname || userStore.username || '未知用户');
const theme = computed(() => {
  return appStore.theme;
});
const isSuperAdmin = computed(() => userStore.role === 'super_admin');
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

const { modal } = App.useApp();
const handleLogout = () => {
  modal.confirm({
    title: '退出登录',
    content: '确定要退出当前账号吗？',
    okText: '退出',
    cancelText: '取消',
    onOk: () => logout(),
  });
};

const router = useRouter();
const handleUserMenuClick = ({ key }: { key: string | number }) => {
  if (key === 'userSetting') {
    router.push('/team/userSetting');
  } else if (key === 'logout') {
    handleLogout();
  }
};
const handleLocaleClick = ({ key }: { key: string | number }) => {
  changeLocale(String(key));
};

const localeMenu = computed(() => ({
  selectedKeys: [currentLocale.value],
  items: locales.map((item) => ({
    key: item.value,
    label: item.label,
    icon:
      item.value === currentLocale.value
        ? h(CheckmarkOutline, { class: 'tm-icon', style: { width: '1em', height: '1em' } })
        : undefined,
  })),
  onClick: handleLocaleClick,
}));

const userMenu = {
  style: { minWidth: '150px' },
  items: [
    {
      key: 'userSetting',
      label: '个人设置',
      icon: h(SettingsOutline, { class: 'tm-icon', style: { width: '1em', height: '1em' } }),
    },
    {
      key: 'logout',
      label: '退出登录',
      icon: h(LogOutOutline, { class: 'tm-icon', style: { width: '1em', height: '1em' } }),
    },
  ],
  onClick: handleUserMenuClick,
};

const selectedKey = ref('workspace');

const route = useRoute();
const TRANSPARENT_CONTENT_ROUTES = ['AdminOverview', 'OperationLog', 'LoginLog'];
const isTransparentContentPage = computed(
  () =>
    TRANSPARENT_CONTENT_ROUTES.includes(String(route.name)) ||
    ['/team/overview', '/team/operationLog', '/team/loginLog'].includes(route.path.replace(/\/+$/, ''))
);
watch(() => route.path, (newPath) => {
  // 工作台内部 Tab 页也保持高亮工作台
  if (newPath.includes('workspace')) selectedKey.value = 'workspace'
  else if (newPath.includes('overview')) selectedKey.value = 'overview'
  else if (newPath.includes('userManager')) selectedKey.value = 'userManager'
  else if (newPath.includes('roleManager')) selectedKey.value = 'roleManager'
  else if (newPath.includes('operationLog')) selectedKey.value = 'operationLog'
  else if (newPath.includes('loginLog')) selectedKey.value = 'loginLog'
  else if (newPath.includes('/team/userSetting')) selectedKey.value = 'userSetting'
}, { immediate: true });
</script>

<style scoped lang="less">
.tm-icon {
  width: 1em;
  height: 1em;
}

.navbar {
  display: flex;
  justify-content: space-between;
  flex-shrink: 0;
  height: 48px;
  background-color: var(--ant-color-bg-container);
  border-bottom: 1px solid var(--ant-color-border-secondary);
}

.left-side {
  display: flex;
  align-items: center;
  padding-left: 20px;
}

.center-side {
  flex: 1;
}

.right-side {
  display: flex;
  padding-right: 20px;
  list-style: none;

  :deep(.locale-select) {
    border-radius: 20px;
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
    font-size: 16px;
  }
}

.team-shell {
  height: 100vh;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: var(--ant-color-bg-layout);
}

.layout-demo {
  flex: 1;
  min-height: 0;
  padding: 16px;
  gap: 16px;
  background: transparent;

  :deep(.ant-menu-item a) {
    color: inherit;
    text-decoration: none;
  }

  :deep(.ant-layout-sider),
  :deep(.ant-layout-content) {
    background: var(--ant-color-bg-container);
    border-radius: 12px;
    box-shadow: 0 1px 2px rgba(0, 0, 0, 0.04), 0 6px 16px rgba(0, 0, 0, 0.06);
  }

  :deep(.ant-layout-sider) {
    overflow-y: auto;
    overflow-x: hidden;
  }

  :deep(.ant-layout-content) {
    overflow-y: auto;
    overflow-x: hidden;
  }
}

.layout-demo.transparent-content {
  :deep(.ant-layout-content) {
    background: transparent;
    border-radius: 0;
    box-shadow: none;
    overflow: hidden;
    display: flex;
    flex-direction: column;
  }

  .layout-page {
    flex: 1;
    min-height: 0;
    height: auto;
    padding-top: 0;
  }
}

.layout-page {
  padding-top: 12px;
  height: 100%;
  display: flex;
  flex-direction: column;
}
</style>
