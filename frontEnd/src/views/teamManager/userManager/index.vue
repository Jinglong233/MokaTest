<template>
  <div class="user-manager" :class="{ embedded: embeddedInWorkspace }">
    <!-- 顶部标题 -->
    <div class="page-header">
      <Space v-if="!embeddedInWorkspace">
        <span class="page-title">{{ viewMode === 'all' ? '全部用户' : '团队用户管理' }}</span>
      </Space>
      <Space v-else/>
      <Button
        v-permission="'team:member:manage'"
        v-if="viewMode === 'team' && !isPersonalTeam"
        type="primary"
        @click="openInviteModal"
      >
        <template #icon>
          <PersonAddOutline class="tm-icon"/>
        </template>
        邀请成员
      </Button>
    </div>

    <!-- 个人团队提示 -->
    <Alert
      v-if="viewMode === 'team' && isPersonalTeam"
      type="warning"
      show-icon
      style="margin-bottom: 16px"
      title="当前为个人团队（个人工作空间），不支持邀请其他成员。如需多人协作，请创建正式团队。"
    />

    <!-- 视图由角色决定：超管=全部用户(平台级)，团队管理员=团队成员；无需手动切换 -->

    <!-- 团队成员视图 -->
    <div v-if="viewMode === 'team'">
      <!-- 搜索栏 -->
      <Card class="search-card">
        <Row :wrap="true" :gutter="[16, 12]" align="middle" class="filter-grid">
          <Col flex="280px">
            <div class="filter-field">
              <label class="filter-label">关键词</label>
              <Input
                v-model:value="queryForm.keyword"
                placeholder="用户名/昵称"
                allow-clear
                @press-enter="handleSearch"
              />
            </div>
          </Col>
          <Col flex="280px">
            <div class="filter-field">
              <label class="filter-label">角色</label>
              <Select
                v-model:value="queryForm.roleId"
                :options="roleSelectOptions"
                placeholder="全部角色"
                allow-clear
                @change="handleSearch"
              />
            </div>
          </Col>
          <Col flex="280px">
            <div class="filter-field">
              <label class="filter-label">状态</label>
              <Select
                v-model:value="queryForm.status"
                :options="statusOptions"
                placeholder="全部状态"
                allow-clear
                @change="handleSearch"
              />
            </div>
          </Col>
          <Col flex="auto">
            <div class="filter-actions">
              <Button type="primary" @click="handleSearch">
                <template #icon>
                  <SearchOutline class="tm-icon"/>
                </template>
                搜索
              </Button>
              <Button @click="handleReset">重置</Button>
            </div>
          </Col>
        </Row>
      </Card>

      <!-- 成员表格 -->
      <Card class="table-card">
        <LoadError v-if="loadError" @retry="loadData"/>
        <Table
          v-else
          size="small"
          :columns="columns"
          :data-source="filteredList"
          :loading="loading"
          :pagination="memberPagination"
          :row-key="(row: TeamMemberVO) => row.userId ?? ''"
          :scroll="{ x: 740 }"
        />
      </Card>
    </div>

    <!-- 全部用户视图（仅超管可见） -->
    <div v-if="viewMode === 'all' && isSuperAdmin">
      <Card class="table-card">
        <template #title>
          <Button type="primary" @click="openCreateUserModal">
            <template #icon>
              <PersonAddOutline class="tm-icon"/>
            </template>
            新建用户
          </Button>
        </template>
        <LoadError v-if="allUserLoadError" @retry="loadAllUsers"/>
        <Table
          v-else
          :columns="allUserColumns"
          :data-source="allUserList"
          :loading="allUserLoading"
          :pagination="allUserPaginationConfig"
          :row-key="(row: UserVO) => row.id ?? ''"
        />
      </Card>
    </div>

    <!-- 用户团队角色抽屉（全部用户视图） -->
    <Drawer
      v-model:open="teamRoleDrawerVisible"
      :size="480"
      :title="teamRoleDrawerTitle"
    >
      <template v-if="selectedUserForTeams">
        <Descriptions :column="1" style="margin-bottom: 16px">
          <DescriptionsItem label="用户名">{{ selectedUserForTeams.username }}</DescriptionsItem>
          <DescriptionsItem label="昵称">{{ selectedUserForTeams.nickname || '-' }}</DescriptionsItem>
          <DescriptionsItem label="全局角色">
            <Tag v-if="selectedUserForTeams.role === 'super_admin'" color="red">超级管理员</Tag>
            <Tag v-else color="blue">普通用户</Tag>
          </DescriptionsItem>
        </Descriptions>
        <Table
          :columns="teamRoleColumns"
          :data-source="selectedUserForTeams.teams || []"
          :pagination="false"
          size="small"
          :row-key="(row: UserTeamVO) => row.teamName ?? ''"
        />
      </template>
    </Drawer>

    <!-- 查看详情弹窗 -->
    <Modal v-model:open="showDetailModal" title="用户详情" :width="520" :footer="null">
      <Descriptions v-if="currentShowUser" :column="1">
        <DescriptionsItem label="用户名">{{ currentShowUser.username }}</DescriptionsItem>
        <DescriptionsItem label="昵称">{{ currentShowUser.nickname }}</DescriptionsItem>
        <DescriptionsItem label="角色">
          <Tag :color="currentShowUser.roleCode === 'admin' ? 'red' : 'blue'">
            {{ currentShowUser.roleName || '-' }}
          </Tag>
        </DescriptionsItem>
        <DescriptionsItem label="状态">
          <Tag v-if="currentShowUser.status === 1" color="green">正常</Tag>
          <Tag v-else color="red">禁用</Tag>
        </DescriptionsItem>
        <DescriptionsItem label="手机">{{ currentShowUser.phone || '-' }}</DescriptionsItem>
        <DescriptionsItem label="邮箱">{{ currentShowUser.email || '-' }}</DescriptionsItem>
        <DescriptionsItem label="加入时间">{{ formatDate(currentShowUser.joinTime) }}</DescriptionsItem>
      </Descriptions>
    </Modal>

    <!-- 分配角色弹窗 -->
    <Modal v-model:open="roleModalVisible" title="分配角色" :width="480">
      <Form ref="roleFormRef" :model="roleForm" layout="vertical">
        <FormItem label="用户名">
          <span>{{ roleForm.username }}</span>
        </FormItem>
        <FormItem label="角色" name="roleId" :rules="roleRules">
          <Select
            v-model:value="roleForm.roleId"
            :options="roleSelectOptions"
            placeholder="请选择角色"
          />
        </FormItem>
      </Form>
      <template #footer>
        <Button @click="roleModalVisible = false">取消</Button>
        <Button type="primary" @click="handleRoleSubmit">确定</Button>
      </template>
    </Modal>

    <!-- 邀请成员弹窗 -->
    <Modal v-model:open="inviteModalVisible" title="邀请成员" :width="700">
      <p class="invite-hint">选择用户加入当前团队（作为团队成员），可同时指定加入的项目和项目角色</p>
      <Form layout="vertical">
        <FormItem label="选择用户" required>
          <Select
            v-model:value="selectedUserIds"
            mode="multiple"
            show-search
            allow-clear
            option-filter-prop="label"
            :loading="userLoading"
            :max-tag-count="5"
            :options="inviteUserOptions"
            :popup-render="renderUserSelectPopup"
            placeholder="请选择要邀请的用户（可多选）"
          />
        </FormItem>
        <Divider style="margin: 16px 0"/>
        <FormItem>
          <Checkbox v-model:checked="inviteForm.assignProjectRole">
            同时加入项目并分配项目角色（可选）
          </Checkbox>
        </FormItem>
        <template v-if="inviteForm.assignProjectRole">
          <FormItem label="选择项目" name="projectId" :rules="projectRules">
            <Select
              v-model:value="inviteForm.projectId"
              :options="projectSelectOptions"
              placeholder="请选择项目（仅当前团队）"
              @change="onInviteProjectChange"
            />
          </FormItem>
          <FormItem label="选择角色" name="projectRoleId">
            <Select
              v-model:value="inviteForm.projectRoleId"
              :options="projectRoleSelectOptions"
              placeholder="不选默认为「项目成员」"
              :disabled="!inviteForm.projectId"
              allow-clear
            />
          </FormItem>
        </template>
      </Form>
      <template #footer>
        <Button @click="inviteModalVisible = false">取消</Button>
        <Button
          type="primary"
          :loading="inviteLoading"
          @click="handleInvite"
        >
          确认邀请
        </Button>
      </template>
    </Modal>

    <!-- 新建用户弹窗（仅超管） -->
    <Modal
      v-model:open="createUserModalVisible"
      title="新建用户"
      :width="520"
      :mask-closable="false"
    >
      <template v-if="!createUserResult">
        <Form :model="createUserForm" layout="vertical">
          <FormItem label="用户名" name="username" :rules="usernameRules">
            <Input
              v-model:value="createUserForm.username"
              placeholder="5-20位，字母、数字、下划线"
            />
          </FormItem>
          <FormItem label="昵称" name="nickname">
            <Input v-model:value="createUserForm.nickname" placeholder="选填"/>
          </FormItem>
          <FormItem label="邮箱" name="email">
            <Input v-model:value="createUserForm.email" placeholder="选填"/>
          </FormItem>
          <FormItem label="手机号" name="phone">
            <Input v-model:value="createUserForm.phone" placeholder="选填"/>
          </FormItem>
        </Form>
      </template>
      <template v-else>
        <Result status="success" title="创建成功"/>
        <div class="pwd-result">
          <p>用户名：<strong>{{ createUserResult.username }}</strong></p>
          <p>
            初始密码：
            <TypographyText code>{{ createUserResult.password }}</TypographyText>
            <Button
              type="text"
              size="small"
              @click="copyText(createUserResult.password)"
            >
              <template #icon>
                <CopyOutline class="tm-icon"/>
              </template>
            </Button>
          </p>
          <p class="pwd-hint">请提醒用户首次登录后修改密码</p>
        </div>
      </template>
      <template #footer>
        <template v-if="!createUserResult">
          <Button @click="createUserModalVisible = false">取消</Button>
          <Button
            type="primary"
            :loading="createUserLoading"
            @click="handleCreateUser"
          >
            确认创建
          </Button>
        </template>
        <Button v-else type="primary" @click="createUserModalVisible = false">关闭</Button>
      </template>
    </Modal>

    <!-- 重置密码弹窗（仅超管） -->
    <Modal
      v-model:open="resetPwdModalVisible"
      title="重置密码"
      :width="440"
      :mask-closable="false"
    >
      <template v-if="!resetPwdResult">
        <p>
          确认重置用户 <strong>{{ resetPwdTarget?.username || '-' }}</strong> 的密码？
        </p>
        <p class="pwd-hint">系统将生成新的随机密码，重置后原密码将失效</p>
      </template>
      <template v-else>
        <Result status="success" title="重置成功"/>
        <div class="pwd-result">
          <p>用户名：<strong>{{ resetPwdResult.username }}</strong></p>
          <p>
            新密码：
            <TypographyText code>{{ resetPwdResult.password }}</TypographyText>
            <Button
              type="text"
              size="small"
              @click="copyText(resetPwdResult!.password)"
            >
              <template #icon>
                <CopyOutline class="tm-icon"/>
              </template>
            </Button>
          </p>
          <p class="pwd-hint">请提醒用户使用新密码登录</p>
        </div>
      </template>
      <template #footer>
        <template v-if="!resetPwdResult">
          <Button @click="resetPwdModalVisible = false">取消</Button>
          <Button
            danger
            :loading="resetPwdLoading"
            @click="handleResetPwd"
          >
            确认重置
          </Button>
        </template>
        <Button v-else type="primary" @click="resetPwdModalVisible = false">关闭</Button>
      </template>
    </Modal>
  </div>
</template>

<script setup lang="ts">
  import { computed, h, onMounted, reactive, ref, resolveDirective, watch, withDirectives } from 'vue';
  import type { Component, VNode, VNodeChild } from 'vue';
  import {
    Alert,
    App,
    Button,
    Card,
    Checkbox,
    Col,
    Descriptions,
    DescriptionsItem,
    Divider,
    Drawer,
    Form,
    FormItem,
    Input,
    Modal,
    Popconfirm,
    Result,
    Row,
    Select,
    Space,
    Switch,
    Table,
    Tag,
    Tooltip,
    TypographyText,
  } from 'antdv-next';
  import type { FormInstance, Rule, TableColumnsType } from 'antdv-next';
  import {
    CopyOutline,
    LockClosedOutline,
    PersonAddOutline,
    SearchOutline,
    StopOutline,
  } from '@vicons/ionicons5';
  import dayjs from 'dayjs';
  import useTeamStore from '@/store/modules/team';
  import { useUserStore } from '@/store';
  import { usePermissionStore } from '@/store/modules/permission';
  import useLoadState from '@/hooks/useLoadState';
  import LoadError from '@/components/load-error/index.vue';
  import { TeamMemberVO } from '@/types/vo/TeamMemberVO';
  import { UserVO } from '@/types/vo/UserVO';
  import { UserTeamVO } from '@/types/vo/UserTeamVO';
  import { Role } from '@/types/domain/Role';
  import { Team } from '@/types/domain/Team';
  import {
    getTeamMembers,
    updateTeamMemberRole,
    removeTeamMember,
    updateTeamMemberStatus,
    addTeamMember,
    getTeamList,
  } from '@/api/MyApi/team';
  import { getRoleList } from '@/api/MyApi/rbac';
  import { getProjectListByTeamId, getProjectRoleOptions } from '@/api/MyApi/project';
  import { Project } from '@/types/domain/Project';
  import {
    getInviteUserList,
    getUserList,
    getUserInfo,
    adminCreateUser,
    adminResetPwd,
    updateUserStatus,
  } from '@/api/MyApi/user';

  const vPermission = resolveDirective('permission');

  const { message, modal } = App.useApp();

  const teamStore = useTeamStore();
  const userStore = useUserStore();
  const permissionStore = usePermissionStore();

  const props = defineProps<{ embeddedInWorkspace?: boolean }>();

  // 当前团队下是否拥有成员管理能力（团队管理员/超管），用于控制管理类按钮与角色列表加载
  const canManageMember = computed(() =>
    permissionStore.hasPermission('team:member:manage')
  );

  // 团队选择器
  const teamOptions = ref<Team[]>([]);
  const currentTeamId = ref<number | undefined>(teamStore.teamId || undefined);

  // 当前团队是否为个人团队（个人工作空间，不支持邀请成员）
  const isPersonalTeam = computed(() => {
    const tid = teamStore.teamId;
    const t = teamOptions.value.find((it) => String(it.id) === String(tid));
    return t?.isPersonal === 1;
  });

  const loadTeams = async () => {
    try {
      const res: any = await getTeamList();
      if (res.code === 200 && res.data) {
        teamOptions.value = res.data;
        // 如果当前没有选中团队，且有团队数据，默认选中第一个
        if (!currentTeamId.value && teamOptions.value.length > 0) {
          currentTeamId.value = teamOptions.value[0].id;
          teamStore.setTeam(
            String(currentTeamId.value),
            teamOptions.value[0].teamName || ''
          );
        }
      }
    } catch (e) {
      console.error(e);
    }
  };

  const loadCurrentUserRole = async () => {
    try {
      const res: any = await getUserInfo();
      if (res.code === 200 && res.data) {
        currentUserRole.value = res.data.role || '';
        // 同步更新 store，方便其他组件使用
        userStore.setInfo(res.data);
      }
    } catch (e) {
      console.error('加载当前用户信息失败', e);
    }
  };

  const handleTeamChange = (teamId: number) => {
    const team = teamOptions.value.find((t) => t.id === teamId);
    if (team) {
      teamStore.setTeam(String(teamId), team.teamName || '');
    }
  };

  // 当前登录用户ID
  const loginUserId = computed(() => Number(userStore.id));

  // 判断是否为当前用户自己
  const isSelf = (userId?: number) => {
    return userId != null && userId === loginUserId.value;
  };

  // 判断目标成员是否为超级管理员（超管不可被移除、禁用、修改角色）
  const isSuperAdminMember = (record?: TeamMemberVO) => {
    return record?.superAdmin === true;
  };

  // 当前登录用户是否为超级管理员
  const currentUserRole = ref<string>('');
  const isSuperAdmin = computed(() => currentUserRole.value === 'super_admin');

  // 视图模式：team-团队成员，all-全部用户
  // 嵌入工作台时保持「团队成员」视图；独立页面时由角色决定默认视图
  const viewMode = ref<'team' | 'all'>(
    props.embeddedInWorkspace ? 'team' : (userStore.role === 'super_admin' ? 'all' : 'team')
  );

  // 角色列表
  const roleList = ref<Role[]>([]);

  // 判断当前用户是否为管理员
  const isAdmin = computed(() => {
    const currentUser = memberList.value.find(
      (m) => m.userId === loginUserId.value
    );
    return currentUser?.roleCode === 'admin' || currentUser?.roleCode === 'team_admin';
  });

  // ========== 搜索表单 ==========
  const queryForm = reactive({
    keyword: '',
    roleId: undefined as number | undefined,
    status: undefined as number | undefined,
  });

  const statusOptions = [
    { label: '正常', value: 1 },
    { label: '禁用', value: 0 },
  ];
  const roleSelectOptions = computed(() =>
    roleList.value.map((r) => ({ label: r.name, value: r.id as number }))
  );

  const handleSearch = () => {
    pagination.page = 1;
  };

  const handleReset = () => {
    queryForm.keyword = '';
    queryForm.roleId = undefined;
    queryForm.status = undefined;
    handleSearch();
  };

  // ========== 表格数据 ==========
  const { loading, loadError, track } = useLoadState();
  const memberList = ref<TeamMemberVO[]>([]);
  const filteredList = computed(() => {
    let list = memberList.value;
    if (queryForm.keyword) {
      const key = queryForm.keyword.toLowerCase();
      list = list.filter(
        (m) =>
          m.username?.toLowerCase().includes(key) ||
          m.nickname?.toLowerCase().includes(key)
      );
    }
    if (queryForm.roleId !== undefined) {
      list = list.filter((m) => m.roleId === queryForm.roleId);
    }
    if (queryForm.status !== undefined) {
      list = list.filter((m) => m.status === queryForm.status);
    }
    return list;
  });

  const pagination = reactive({
    page: 1,
    pageSize: 10,
  });

  const handlePageChange = (page: number) => {
    pagination.page = page;
  };

  const memberPagination = computed(() => ({
    current: pagination.page,
    pageSize: pagination.pageSize,
    total: filteredList.value.length,
    showTotal: (total: number) => `共 ${total} 条`,
    onChange: (page: number) => handlePageChange(page),
  }));

  // ========== 全部用户（仅超管） ==========
  const {
    loading: allUserLoading,
    loadError: allUserLoadError,
    track: trackAllUsers,
  } = useLoadState();
  const allUserList = ref<UserVO[]>([]);
  const allUserPagination = reactive({
    page: 1,
    pageSize: 10,
  });

  const allUserPaginationConfig = computed(() => ({
    current: allUserPagination.page,
    pageSize: allUserPagination.pageSize,
    total: allUserList.value.length,
    showTotal: (total: number) => `共 ${total} 条`,
    onChange: (page: number) => handleAllUserPageChange(page),
  }));

  const iconVNode = (icon: Component) =>
    h(icon, { class: 'tm-icon', style: { width: '1em', height: '1em' } });

  const tagColorOf = (type: 'error' | 'success' | 'info' | 'warning' | 'default') => {
    switch (type) {
      case 'error':
        return 'red';
      case 'success':
        return 'green';
      case 'warning':
        return 'orange';
      case 'default':
        return undefined;
      default:
        return 'blue';
    }
  };

  const allUserColumns: TableColumnsType<UserVO> = [
    { title: '用户名', dataIndex: 'username', key: 'username' },
    { title: '昵称', dataIndex: 'nickname', key: 'nickname' },
    { title: '邮箱', dataIndex: 'email', key: 'email' },
    { title: '手机', dataIndex: 'phone', key: 'phone' },
    {
      title: '角色',
      key: 'role',
      render(_, row) {
        const children: VNodeChild[] = [];
        if (row.role === 'super_admin') {
          children.push(h(Tag, { color: 'red' }, { default: () => '超级管理员' }));
        }
        if (row.teams && row.teams.length > 0) {
          children.push(
            h(
              Button,
              { size: 'small', type: 'link', onClick: () => openTeamRoleDrawer(row) },
              { default: () => `${row.teams!.length} 个团队` }
            )
          );
        } else if (row.role !== 'super_admin') {
          children.push(h('span', { style: 'color: var(--color-text-3)' }, '-'));
        }
        return h(Space, { size: 4 }, { default: () => children });
      },
    },
    {
      title: '状态',
      key: 'status',
      render(_, row) {
        const ok = Number(row.status) === 1;
        return h(
          Tag,
          { color: ok ? 'green' : 'red' },
          { default: () => (ok ? '正常' : '禁用') }
        );
      },
    },
    {
      title: '操作',
      key: 'operations',
      width: 220,
      render(_, row) {
        return renderAllUserActions(row);
      },
    },
  ];

  // 禁用态操作按钮（带悬浮原因说明）
  const disabledActionBtn = (icon: Component | undefined, text: string, tip: string) =>
    h(
      Tooltip,
      { title: tip },
      {
        default: () =>
          h('span', { style: 'display: inline-block; cursor: not-allowed' }, [
            h(
              Button,
              { size: 'small', type: 'text', disabled: true },
              {
                icon: icon ? () => iconVNode(icon) : undefined,
                default: () => text,
              }
            ),
          ]),
      }
    );

  const renderAllUserActions = (row: UserVO): VNodeChild => {
    const children: VNodeChild[] = [];
    if (row.role === 'super_admin') {
      children.push(disabledActionBtn(LockClosedOutline, '重置密码', '超级管理员密码不可被重置'));
    } else {
      children.push(
        h(
          Button,
          { size: 'small', type: 'text', onClick: () => openResetPwdModal(row) },
          { icon: () => iconVNode(LockClosedOutline), default: () => '重置密码' }
        )
      );
    }
    const enabled = Number(row.status) === 1;
    if (row.role === 'super_admin') {
      children.push(disabledActionBtn(StopOutline, '禁用', '超级管理员不可被禁用'));
    } else if (String(row.id) === String(loginUserId.value)) {
      children.push(disabledActionBtn(StopOutline, enabled ? '禁用' : '启用', '不能禁用/启用自己'));
    } else {
      children.push(
        h(
          Popconfirm,
          {
            title: enabled ? '禁用用户' : '启用用户',
            description: enabled
              ? '禁用后该用户将无法登录，现有会话立即失效，确定禁用吗？'
              : '确定启用该用户吗？',
            okText: enabled ? '禁用' : '启用',
            cancelText: '取消',
            onConfirm: () => handleToggleUserStatus(row),
          },
          {
            default: () =>
              h(
                Button,
                {
                  size: 'small',
                  type: 'text',
                  danger: enabled,
                  style: !enabled ? { color: '#52c41a' } : undefined,
                },
                {
                  icon: () => iconVNode(StopOutline),
                  default: () => (enabled ? '禁用' : '启用'),
                }
              ),
          }
        )
      );
    }
    return h(Space, { size: 4 }, { default: () => children });
  };

  // 用户团队角色抽屉
  const teamRoleDrawerVisible = ref(false);
  const selectedUserForTeams = ref<UserVO | null>(null);
  const teamRoleDrawerTitle = computed(() =>
    selectedUserForTeams.value
      ? `${selectedUserForTeams.value.nickname || selectedUserForTeams.value.username} 的团队角色`
      : '团队角色'
  );

  const openTeamRoleDrawer = (record: UserVO) => {
    selectedUserForTeams.value = record;
    teamRoleDrawerVisible.value = true;
  };

  const teamRoleColumns: TableColumnsType<UserTeamVO> = [
    { title: '团队名称', dataIndex: 'teamName', key: 'teamName' },
    {
      title: '角色',
      key: 'roleName',
      render(_, row) {
        return h(
          Tag,
          { color: tagColorOf(getRoleTagType(row.roleCode)) },
          { default: () => row.roleName || row.roleCode || '-' }
        );
      },
    },
    {
      title: '状态',
      key: 'status',
      width: 80,
      render(_, row) {
        return h(
          Tag,
          { color: row.status === 1 ? 'green' : 'red' },
          { default: () => (row.status === 1 ? '正常' : '禁用') }
        );
      },
    },
  ];

  // 角色标签（映射为 antd 颜色）
  const getRoleTagType = (roleCode?: string): 'error' | 'success' | 'info' | 'warning' | 'default' => {
    switch (roleCode) {
      case 'admin':
      case 'team_admin':
        return 'error';
      case 'test_leader':
        return 'warning';
      case 'tester':
        return 'info';
      case 'developer':
      case 'readonly':
        return 'default';
      default:
        return 'info';
    }
  };

  const handleAllUserPageChange = (page: number) => {
    allUserPagination.page = page;
  };

  const loadAllUsers = async () => {
    if (!isSuperAdmin.value) return;
    const res: any = await trackAllUsers(getUserList());
    if (res?.code === 200 && res.data) {
      allUserList.value = res.data;
    } else {
      allUserList.value = [];
      if (res) allUserLoadError.value = true;
    }
  };

  // 切换视图模式时加载对应数据
  watch(
    () => viewMode.value,
    (mode) => {
      if (mode === 'all') {
        loadAllUsers();
      }
    }
  );

  // 成员表格渲染：状态列（超管/本人/团队管理员禁用，带悬浮说明）
  const renderStatusSwitch = (row: TeamMemberVO): VNodeChild => {
    const sw = (disabled: boolean) =>
      h(Switch, {
        size: 'small',
        checked: row.status === 1,
        disabled,
        onChange: (val: boolean) => handleStatusChange(row, val),
      });
    const withTip = (node: VNodeChild, tip: string) =>
      h(Tooltip, { title: tip }, { default: () => h('span', [node]) });
    if (isSuperAdminMember(row)) {
      return withTip(sw(true), '超级管理员不可被禁用');
    }
    if (isSelf(row.userId)) {
      return withTip(sw(true), '不能操作自己的状态');
    }
    if (row.teamOwner) {
      return withTip(sw(true), '团队管理员不可被禁用，请先在团队设置中变更团队管理员');
    }
    return sw(!isAdmin.value);
  };

  // 成员表格渲染：操作列
  const renderMemberActions = (row: TeamMemberVO): VNodeChild => {
    const children: VNodeChild[] = [
      h(
        Button,
        { size: 'small', type: 'text', onClick: () => viewUserInfo(row) },
        { default: () => '查看' }
      ),
    ];
    if (canManageMember.value) {
      if (isSuperAdminMember(row)) {
        children.push(disabledActionBtn(undefined, '分配角色', '超级管理员角色不可修改'));
      } else if (row.teamOwner) {
        children.push(
          disabledActionBtn(undefined, '分配角色', '团队管理员的角色不可修改（其管理员身份来自团队设置）')
        );
      } else if (!isSelf(row.userId)) {
        children.push(
          withDirectives(
            h(
              Button,
              { size: 'small', type: 'text', onClick: () => openRoleModal(row) },
              { default: () => '分配角色' }
            ),
            [[vPermission, 'team:role:manage']]
          )
        );
      }

      if (isSuperAdminMember(row)) {
        children.push(disabledActionBtn(undefined, '移除', '超级管理员不可被移除'));
      } else if (row.teamOwner) {
        children.push(
          disabledActionBtn(undefined, '移除', '团队管理员不可被移除，请先在团队设置中变更团队管理员')
        );
      } else if (isSelf(row.userId)) {
        children.push(disabledActionBtn(undefined, '移除', '不能移除自己'));
      } else {
        children.push(
          h(
            Popconfirm,
            {
              title: '移除成员',
              description: `确定将成员「${row.nickname || row.username}」从团队移除吗？其在团队内各项目的角色将一并移除。`,
              okText: '移除',
              cancelText: '取消',
              onConfirm: () => handleRemove(row),
            },
            {
              default: () =>
                withDirectives(
                  h(
                    Button,
                    { size: 'small', type: 'text', danger: true },
                    { default: () => '移除' }
                  ),
                  [[vPermission, 'team:member:manage']]
                ),
            }
          )
        );
      }
    }
    return h(Space, { size: 4 }, { default: () => children });
  };

  const columns: TableColumnsType<TeamMemberVO> = [
    { title: '用户名', dataIndex: 'username', key: 'username', width: 90 },
    { title: '昵称', dataIndex: 'nickname', key: 'nickname', width: 110 },
    {
      title: '角色',
      key: 'role',
      width: 140,
      render(_, row) {
        const isAdminRole = row.roleCode === 'admin' || row.roleCode === 'team_admin';
        const children: VNodeChild[] = [
          h(
            Tag,
            { color: isAdminRole ? 'red' : 'blue' },
            { default: () => row.roleName || '-' }
          ),
        ];
        if (row.superAdmin) {
          children.push(h(Tag, { color: 'red' }, { default: () => '超管' }));
        }
        return h(Space, { size: 4 }, { default: () => children });
      },
    },
    {
      title: '状态',
      key: 'status',
      width: 80,
      render(_, row) {
        return renderStatusSwitch(row);
      },
    },
    {
      title: '加入时间',
      key: 'joinTime',
      width: 130,
      render(_, row) {
        return formatDate(row.joinTime);
      },
    },
    {
      title: '操作',
      key: 'operations',
      width: 190,
      fixed: 'right',
      render(_, row) {
        return renderMemberActions(row);
      },
    },
  ];

  // ========== 加载数据 ==========
  const loadRoles = async () => {
    // 普通成员无成员管理权限，跳过角色列表加载，避免触发 403 提示
    if (!canManageMember.value) {
      roleList.value = [];
      return;
    }
    try {
      const res: any = await getRoleList(teamStore.teamId || undefined);
      if (res.code === 200 && res.data) {
        // 用户管理只分配「团队级」身份：仅 普通成员。
        // 团队管理员唯一来源是 team.owner_id（团队设置中变更）；
        // 项目管理员、各类自定义模板都是项目级，需在「项目成员」入口按项目分配。
        const teamLevelCodes = ['team_member', 'member'];
        roleList.value = (res.data as Role[]).filter(
          (r) => r.code != null && teamLevelCodes.includes(r.code)
        );
      }
    } catch (e) {
      console.error(e);
    }
  };

  const loadData = async () => {
    if (!teamStore.teamId) {
      memberList.value = [];
      return;
    }
    const res: any = await track(getTeamMembers(teamStore.teamId));
    if (res?.code === 200 && res.data) {
      memberList.value = res.data;
    } else {
      memberList.value = [];
      if (res) loadError.value = true;
    }
  };

  // ========== 查看详情 ==========
  const currentShowUser = ref<TeamMemberVO | null>(null);
  const showDetailModal = computed({
    get: () => currentShowUser.value != null,
    set: (v: boolean) => {
      if (!v) currentShowUser.value = null;
    },
  });
  const viewUserInfo = (record: TeamMemberVO) => {
    currentShowUser.value = record;
  };

  // ========== 分配角色 ==========
  const roleModalVisible = ref(false);
  const roleFormRef = ref<FormInstance>();
  const roleForm = reactive({
    userId: undefined as number | undefined,
    username: '',
    roleId: undefined as number | undefined,
  });
  const roleRules: Rule[] = [
    { required: true, message: '请选择角色', trigger: 'change' },
  ];

  const openRoleModal = (record: TeamMemberVO) => {
    roleForm.userId = record.userId;
    roleForm.username = record.username || '';
    roleForm.roleId = record.roleId;
    roleModalVisible.value = true;
  };

  const handleRoleSubmit = async () => {
    try {
      await roleFormRef.value?.validate();
    } catch {
      return;
    }
    if (!roleForm.userId || !teamStore.teamId || !roleForm.roleId) {
      message.warning('缺少参数');
      return;
    }
    try {
      const res: any = await updateTeamMemberRole({
        teamId: teamStore.teamId,
        userId: roleForm.userId,
        roleId: roleForm.roleId,
      });
      if (res.code === 200) {
        message.success('角色分配成功');
        roleModalVisible.value = false;
        await loadData();
      } else {
        message.error(res.msg || '角色分配失败');
      }
    } catch (e) {
      console.error(e);
      message.error('角色分配失败');
    }
  };

  // ========== 移除成员 ==========
  const handleRemove = async (record: TeamMemberVO) => {
    if (!record.userId || !teamStore.teamId) return;
    try {
      const res: any = await removeTeamMember({
        teamId: teamStore.teamId,
        userId: record.userId,
      });
      if (res.code === 200) {
        message.success('移除成功');
        await loadData();
      } else {
        message.error(res.msg || '移除失败');
      }
    } catch (e) {
      console.error(e);
      message.error('移除失败');
    }
  };

  // ========== 状态切换 ==========
  const doUpdateStatus = async (record: TeamMemberVO, val: boolean) => {
    if (!teamStore.teamId || !record.userId) return;
    try {
      const res: any = await updateTeamMemberStatus({
        teamId: teamStore.teamId,
        userId: record.userId,
        status: val ? 1 : 0,
      });
      if (res.code === 200) {
        message.success('状态更新成功');
        await loadData();
      } else {
        message.error(res.msg || '状态更新失败');
      }
    } catch (e) {
      console.error(e);
      message.error('状态更新失败');
    }
  };

  const handleStatusChange = async (record: TeamMemberVO, val: boolean) => {
    if (!record.userId || !teamStore.teamId) return;
    // 禁用是高危操作，二次确认；启用低风险直接执行（switch 用受控 value，取消不会残留态）
    if (!val) {
      modal.confirm({
        title: '禁用成员',
        content: `确定禁用成员「${record.nickname || record.username}」吗？禁用后其将无法在该团队下进行任何操作。`,
        okText: '禁用',
        cancelText: '取消',
        onOk: () => doUpdateStatus(record, val),
      });
      return;
    }
    await doUpdateStatus(record, val);
  };

  // ========== 邀请成员 ==========
  const inviteModalVisible = ref(false);
  const inviteLoading = ref(false);
  const userLoading = ref(false);
  const userOptions = ref<UserVO[]>([]);
  const selectedUserIds = ref<string[]>([]);

  const inviteUserOptions = computed(() =>
    userOptions.value.map((u) => ({
      label: `${u.nickname || u.username}（${u.username}）`,
      value: String(u.id),
    }))
  );

  // 用户下拉全选
  const isAllUsersSelected = computed(
    () => userOptions.value.length > 0 && selectedUserIds.value.length === userOptions.value.length
  );
  const isUserSelectionPartial = computed(
    () => selectedUserIds.value.length > 0 && !isAllUsersSelected.value
  );
  const toggleSelectAllUsers = (checked: boolean) => {
    selectedUserIds.value = checked
      ? userOptions.value.map((u) => String(u.id))
      : [];
  };

  // 下拉面板顶部「全选」
  const renderUserSelectPopup = (menu: VNode) => [
    h('div', { class: 'select-all-row' }, [
      h(
        Checkbox,
        {
          checked: isAllUsersSelected.value,
          indeterminate: isUserSelectionPartial.value,
          onChange: (e: { target: { checked: boolean } }) =>
            toggleSelectAllUsers(e.target.checked),
        },
        { default: () => `全选（${selectedUserIds.value.length}/${userOptions.value.length}）` }
      ),
    ]),
    menu,
  ];

  // 角色下拉中的特殊选项：项目管理员（值用负数占位，提交时转换为 assignAsProjectAdmin）
  const PROJECT_ADMIN_OPTION_VALUE = -1;
  const projectList = ref<Project[]>([]);
  const projectRoleList = ref<Role[]>([]);
  const inviteForm = reactive({
    assignProjectRole: false,
    projectId: undefined as number | undefined,
    projectRoleId: undefined as number | undefined,
  });
  const projectRules: Rule[] = [
    { required: true, message: '请选择项目', trigger: 'change' },
  ];

  const projectSelectOptions = computed(() =>
    projectList.value.map((p) => ({ label: p.projectName, value: p.id as number }))
  );
  const projectRoleSelectOptions = computed(() => [
    {
      label: '项目管理员（将替换现任项目管理员，多选用户时不可选）',
      value: PROJECT_ADMIN_OPTION_VALUE,
      disabled: selectedUserIds.value.length > 1,
    },
    ...projectRoleList.value.map((r) => ({ label: r.name, value: r.id as number })),
  ]);

  // 多选用户时不支持指定项目管理员（owner_id 单人），自动清掉该选择
  watch(
    () => selectedUserIds.value.length,
    (len) => {
      if (len > 1 && inviteForm.projectRoleId === PROJECT_ADMIN_OPTION_VALUE) {
        inviteForm.projectRoleId = undefined;
        message.info('多选用户时不支持指定项目管理员，已切换为默认角色');
      }
    }
  );

  const loadInviteProjectList = async () => {
    if (!teamStore.teamId) {
      projectList.value = [];
      return;
    }
    try {
      const res: any = await getProjectListByTeamId(String(teamStore.teamId));
      projectList.value = res.code === 200 && res.data ? res.data : [];
    } catch (e) {
      console.error(e);
      projectList.value = [];
    }
  };

  // 切换项目时加载该项目可分配的模板角色（全局模板 + 该项目模板）
  const onInviteProjectChange = async (projectId?: number) => {
    inviteForm.projectRoleId = undefined;
    projectRoleList.value = [];
    if (!projectId) return;
    try {
      const res: any = await getProjectRoleOptions(projectId, {
        headers: { 'X-Project-Id': String(projectId) },
      });
      const all: Role[] = res.code === 200 && res.data ? res.data : [];
      // 项目级可分配角色 = 自定义模板(TEMPLATE)；项目管理员走 owner_id，用特殊选项表示
      projectRoleList.value = all.filter((r) => r.scopeType === 'TEMPLATE');
    } catch (e) {
      console.error(e);
    }
  };

  const openInviteModal = async () => {
    selectedUserIds.value = [];
    inviteForm.assignProjectRole = false;
    inviteForm.projectId = undefined;
    inviteForm.projectRoleId = undefined;
    projectRoleList.value = [];
    inviteModalVisible.value = true;
    if (!teamStore.teamId) return;
    userLoading.value = true;
    loadInviteProjectList();
    try {
      const res: any = await getInviteUserList(teamStore.teamId);
      if (res.code === 200 && res.data) {
        userOptions.value = res.data;
      }
    } catch (e) {
      console.error(e);
    } finally {
      userLoading.value = false;
    }
  };

  const handleInvite = async () => {
    if (!teamStore.teamId || selectedUserIds.value.length === 0) {
      message.warning('请选择要邀请的用户');
      return;
    }
    if (inviteForm.assignProjectRole) {
      if (!inviteForm.projectId) {
        message.warning('请选择项目');
        return;
      }
      if (
        inviteForm.projectRoleId === PROJECT_ADMIN_OPTION_VALUE &&
        selectedUserIds.value.length > 1
      ) {
        message.warning('指定项目管理员时一次只能邀请一个用户');
        return;
      }
    }
    const assignAsProjectAdmin =
      inviteForm.assignProjectRole &&
      inviteForm.projectRoleId === PROJECT_ADMIN_OPTION_VALUE;
    inviteLoading.value = true;
    try {
      const res: any = await addTeamMember({
        teamId: teamStore.teamId,
        userList: selectedUserIds.value,
        assignProjectRole: inviteForm.assignProjectRole,
        projectId: inviteForm.projectId,
        projectRoleId:
          inviteForm.assignProjectRole && !assignAsProjectAdmin
            ? inviteForm.projectRoleId
            : undefined,
        assignAsProjectAdmin,
      });
      if (res.code === 200) {
        message.success('邀请成功');
        inviteModalVisible.value = false;
        await loadData();
      } else {
        message.error(res.msg || '邀请失败');
      }
    } catch (e) {
      console.error(e);
      message.error('邀请失败');
    } finally {
      inviteLoading.value = false;
    }
  };

  // ========== 新建用户（仅超管） ==========
  const createUserModalVisible = ref(false);
  const createUserLoading = ref(false);
  const createUserResult = ref<{ username: string; password: string } | null>(null);
  const createUserForm = reactive({
    username: '',
    nickname: '',
    email: '',
    phone: '',
  });
  const usernameRules: Rule[] = [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 5, max: 20, message: '用户名长度为5-20个字符', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]+$/, message: '用户名只能包含字母、数字和下划线', trigger: 'blur' },
  ];

  const openCreateUserModal = () => {
    createUserForm.username = '';
    createUserForm.nickname = '';
    createUserForm.email = '';
    createUserForm.phone = '';
    createUserResult.value = null;
    createUserModalVisible.value = true;
  };

  const handleCreateUser = async () => {
    if (!createUserForm.username) {
      message.warning('用户名为必填项');
      return;
    }
    if (createUserForm.username.length < 5 || createUserForm.username.length > 20) {
      message.warning('用户名长度需要5-20位');
      return;
    }
    if (!/^[a-zA-Z0-9_]+$/.test(createUserForm.username)) {
      message.warning('用户名只能包含字母、数字和下划线');
      return;
    }
    createUserLoading.value = true;
    try {
      const res: any = await adminCreateUser({
        username: createUserForm.username,
        nickname: createUserForm.nickname || undefined,
        email: createUserForm.email || undefined,
        phone: createUserForm.phone || undefined,
      });
      if (res.code === 200 && res.data) {
        createUserResult.value = res.data;
        await loadAllUsers();
      } else {
        message.error(res.msg || '新建用户失败');
      }
    } catch (e) {
      console.error(e);
      message.error('新建用户失败');
    } finally {
      createUserLoading.value = false;
    }
  };

  // ========== 重置密码（仅超管） ==========
  const resetPwdModalVisible = ref(false);
  const resetPwdLoading = ref(false);
  const resetPwdTarget = ref<UserVO | null>(null);
  const resetPwdResult = ref<{ username: string; password: string } | null>(null);

  const openResetPwdModal = (record: UserVO) => {
    resetPwdTarget.value = record;
    resetPwdResult.value = null;
    resetPwdModalVisible.value = true;
  };

  const handleResetPwd = async () => {
    const target = resetPwdTarget.value;
    if (!target || target.id == null) return;
    resetPwdLoading.value = true;
    try {
      const res: any = await adminResetPwd({
        userId: target.id,
      });
      if (res.code === 200 && res.data) {
        resetPwdResult.value = res.data;
      } else {
        message.error(res.msg || '重置密码失败');
      }
    } catch (e) {
      console.error(e);
      message.error('重置密码失败');
    } finally {
      resetPwdLoading.value = false;
    }
  };

  // ========== 启用/禁用用户（仅超管，全部用户视图） ==========
  const handleToggleUserStatus = async (record: UserVO) => {
    if (record.id == null) return;
    const enabling = !(Number(record.status) === 1);
    try {
      const res: any = await updateUserStatus(record.id, enabling ? 1 : 0);
      if (res.code === 200) {
        message.success(enabling ? '已启用' : '已禁用');
        await loadAllUsers();
      } else {
        message.error(res.msg || '操作失败');
      }
    } catch (e) {
      console.error(e);
      message.error('操作失败');
    }
  };

  // ========== 工具函数 ==========
  const formatDate = (date?: string) => {
    if (!date) return '-';
    return dayjs(date).format('YYYY-MM-DD HH:mm');
  };

  const copyText = async (text?: string) => {
    if (!text) return;
    try {
      await navigator.clipboard.writeText(text);
      message.success('已复制');
    } catch {
      message.warning('复制失败，请手动复制');
    }
  };

  // 监听团队变化
  watch(
    () => teamStore.teamId,
    async () => {
      currentTeamId.value = teamStore.teamId || undefined;
      await loadCurrentUserRole();
      await loadTeams();
      await loadRoles();
      await loadData();
    },
    { immediate: true }
  );

  onMounted(async () => {
    await loadCurrentUserRole();
    if (props.embeddedInWorkspace) {
      viewMode.value = 'team';
      await loadTeams();
      await loadRoles();
      await loadData();
      return;
    }
    // 超管：用户管理只展示「全部用户」（平台级），团队成员管理已并入「团队管理」
    if (isSuperAdmin.value) {
      viewMode.value = 'all';
      await loadAllUsers();
      return;
    }
    await loadTeams();
    await loadRoles();
    await loadData();
  });
</script>

<style scoped lang="less">
  .user-manager {
    padding: 8px 20px 20px;
  }

  .user-manager.embedded {
    padding: 0;
  }

  .page-header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-bottom: 8px;
  }

  .page-title {
    font-size: 18px;
    font-weight: 600;
    color: var(--color-text-1);
  }

  .search-card {
    margin-bottom: 16px;
  }

  .filter-grid {
    margin: 0;
  }

  .filter-field {
    display: flex;
    align-items: center;
    gap: 8px;

    :deep(.ant-input-affix-wrapper),
    :deep(.ant-input),
    :deep(.ant-select) {
      flex: 1;
      min-width: 0;
    }
  }

  .filter-label {
    width: 72px;
    flex-shrink: 0;
    font-size: 13px;
    color: var(--color-text-2);
    text-align: right;
    white-space: nowrap;
  }

  .filter-actions {
    display: flex;
    align-items: center;
    gap: 8px;
  }

  .invite-hint {
    margin: 0 0 16px;
    color: var(--color-text-3);
  }

  .pwd-result {
    p {
      margin: 8px 0;
    }
  }

  .pwd-hint {
    color: var(--color-text-3);
    font-size: 12px;
  }
</style>

<style lang="less">
.tm-icon {
  width: 1em;
  height: 1em;
}

.select-all-row {
  padding: 6px 12px;
}
</style>
