<template>
  <div class="team-workspace">
    <!-- 顶部面包屑栏（吸顶半透明） -->
    <div class="breadcrumb-bar">
      <Breadcrumb>
        <BreadcrumbItem v-if="isSuperAdmin">
          <a class="crumb-link" @click="goOverview">平台总览</a>
        </BreadcrumbItem>
        <BreadcrumbItem>{{ teamStore.teamName || '-' }}</BreadcrumbItem>
      </Breadcrumb>
    </div>

    <div class="workspace-layout">
      <!-- 左侧团队列表 -->
      <div class="team-sider">
        <div class="sider-inner">
          <div class="sider-header">
            <span class="sider-title">{{ teamListTitle }}（{{ teamList.length }}）</span>
            <Tooltip v-if="isSuperAdmin" title="新建团队">
              <Button type="text" shape="circle" size="small" @click="openCreateTeam">
                <template #icon>
                  <AddOutline class="btn-icon"/>
                </template>
              </Button>
            </Tooltip>
          </div>
          <Input
            v-model:value="teamKeyword"
            class="team-search"
            placeholder="搜索团队"
            allow-clear
          />
          <div class="team-list">
            <div
              v-for="item in filteredTeamList"
              :key="String(item.id)"
              class="team-item"
              :class="{
                active: String(item.id) === String(teamStore.teamId),
                disabled: item.status === 0,
              }"
              role="button"
              :tabindex="item.status === 0 ? -1 : 0"
              :aria-label="`切换到团队 ${item.teamName}`"
              @click="switchTeam(item)"
              @keydown.enter.space.prevent="switchTeam(item)"
            >
              <div
                class="team-icon"
                :style="
                  String(item.id) === String(teamStore.teamId)
                    ? { background: 'var(--color-primary-6)', color: '#fff' }
                    : getTeamIconStyle(item.teamName)
                "
              >
                {{ (item.teamName || 'T').charAt(0) }}
              </div>
              <div class="team-item-info">
                <div class="team-item-name" :title="item.teamName">{{ item.teamName }}</div>
                <div class="team-item-meta">
                  {{ item.teamNumber || 0 }} 成员 /
                  {{ projectCountByTeam[String(item.id)] || 0 }} 项目
                </div>
              </div>
              <Tag v-if="item.status === 0" color="error" class="team-role-tag">已禁用</Tag>
              <Tag v-else :color="getMyRoleTag(item).type" class="team-role-tag">
                {{ getMyRoleTag(item).text }}
              </Tag>
            </div>
            <div v-if="filteredTeamList.length === 0" class="team-empty">
              <Empty
                :image="Empty.PRESENTED_IMAGE_SIMPLE"
                :description="teamKeyword ? '没有匹配的团队' : '暂无团队'"
              />
            </div>
          </div>
        </div>
      </div>

      <!-- 中间主内容区 -->
      <Card class="workspace-content" variant="borderless">
        <Tabs v-model:active-key="activeTab" class="workspace-tabs">
          <TabPane key="projects" tab="项目列表">
            <!-- 项目指标条（轻量卡） -->
            <Row class="stats-grid" :gutter="[16, 16]">
              <Col v-for="s in projectStatItems" :key="s.key" :xs="12" :lg="6">
                <div class="stat-card">
                  <div class="stat-card-icon" :style="{ background: s.iconBg, color: s.color }">
                    <component :is="s.icon" class="stat-icon"/>
                  </div>
                  <div class="stat-card-info">
                    <div class="stat-card-num">{{ s.value }}</div>
                    <div class="stat-card-label">{{ s.label }}</div>
                  </div>
                </div>
              </Col>
            </Row>

            <!-- 项目工具条 -->
            <div class="project-toolbar">
              <div class="toolbar-left">
                <RadioGroup v-model:value="projectStatusFilter" size="small">
                  <RadioButton value="all">全部</RadioButton>
                  <RadioButton value="normal">正常</RadioButton>
                  <RadioButton value="disabled">已禁用</RadioButton>
                </RadioGroup>
                <span class="toolbar-count">
                  <b>{{ displayProjects.length }}</b> 个项目
                </span>
              </div>
              <div class="toolbar-right">
                <Input
                  v-model:value="projectKeyword"
                  placeholder="搜索项目"
                  allow-clear
                  style="width: 180px"
                />
                <Select v-model:value="sortBy" size="small" style="width: 120px" :options="sortOptions"/>
                <RadioGroup v-model:value="viewMode" size="small">
                  <RadioButton value="list">
                    <ListOutline class="btn-icon"/>
                  </RadioButton>
                  <RadioButton value="grid">
                    <AppsOutline class="btn-icon"/>
                  </RadioButton>
                </RadioGroup>
                <Button
                  v-if="permissionStore.hasPermission('project:create')"
                  type="primary"
                  size="small"
                  @click="openCreateProject"
                >
                  <template #icon>
                    <AddOutline class="btn-icon"/>
                  </template>
                  新建项目
                </Button>
              </div>
            </div>

            <!-- 加载中 -->
            <Spin v-if="loading" size="large" class="workspace-loading"/>
            <LoadError v-else-if="loadError" style="padding-top: 80px" @retry="loadProjects"/>
            <template v-else>
              <!-- 列表视图 -->
              <div
                v-if="viewMode === 'list' && displayProjects.length > 0"
                class="project-list"
              >
                <div
                  v-for="item in displayProjects"
                  :key="item.id"
                  class="project-row"
                  :class="{ disabled: isProjectDisabled(item) }"
                >
                  <div class="project-item-body">
                    <div class="project-icon" :style="getProjectIconStyle(item.projectName)">
                      {{ item.projectName?.charAt(0) || 'P' }}
                    </div>
                    <div class="project-main">
                      <div class="project-title-row">
                        <span class="project-name-text" :title="item.projectName">
                          {{ item.projectName }}
                        </span>
                        <Tag :color="statusTagType(item.status as string)">
                          {{ statusText(item.status as string) }}
                        </Tag>
                        <Tag
                          v-if="item.myRoleName"
                          :color="myRoleTagType(item.myRoleCode)"
                        >{{ item.myRoleName }}</Tag>
                        <span class="creator-line">
                          <PersonOutline class="creator-icon"/>
                          <span>{{ item.createUserName || '-' }}</span>
                          <Tag
                            v-if="superAdminIds.has(String(item.createUserId))"
                            color="error"
                          >超管</Tag>
                        </span>
                      </div>
                      <div class="project-desc-row" :title="item.description || ''">
                        {{ item.description || '暂无描述' }}
                      </div>
                      <div class="project-stats-row">
                        <span class="metric-chip" :class="{ active: (item.apiTotal || 0) > 0 }">
                          接口 {{ item.apiTotal || 0 }}
                        </span>
                        <span class="metric-chip" :class="{ active: (item.uiTotal || 0) > 0 }">
                          UI {{ item.uiTotal || 0 }}
                        </span>
                        <span class="metric-chip" :class="{ active: (item.planTotal || 0) > 0 }">
                          计划 {{ item.planTotal || 0 }}
                        </span>
                      </div>
                    </div>
                    <div class="project-action">
                      <Tooltip title="编辑">
                        <Button
                          v-permission="'project:update'"
                          type="text"
                          shape="circle"
                          size="small"
                          @click.stop="openEditProject(item)"
                        >
                          <template #icon>
                            <CreateOutline class="btn-icon"/>
                          </template>
                        </Button>
                      </Tooltip>
                      <Tooltip title="删除">
                        <Button
                          v-permission="PROJECT_DELETE"
                          type="text"
                          shape="circle"
                          size="small"
                          danger
                          @click.stop="handleDeleteProject(item)"
                        >
                          <template #icon>
                            <TrashOutline class="btn-icon"/>
                          </template>
                        </Button>
                      </Tooltip>
                      <Button
                        v-if="isProjectDisabled(item)"
                        size="small"
                        disabled
                      >
                        不可进入
                      </Button>
                      <Button
                        v-else
                        type="primary"
                        size="small"
                        @click.stop="enterProject(item)"
                      >
                        进入
                      </Button>
                    </div>
                  </div>
                </div>
              </div>

              <!-- 网格视图 -->
              <div v-else-if="viewMode === 'grid' && displayProjects.length > 0" class="project-grid-wrap">
                <Row :gutter="[16, 16]">
                  <Col v-for="item in displayProjects" :key="item.id" :xs="24" :lg="12">
                    <div class="project-grid-card" :class="{ disabled: isProjectDisabled(item) }">
                      <div class="grid-card-header">
                        <div class="project-icon" :style="getProjectIconStyle(item.projectName)">
                          {{ item.projectName?.charAt(0) || 'P' }}
                        </div>
                        <div class="grid-card-title">
                          <span class="project-name-text" :title="item.projectName">
                            {{ item.projectName }}
                          </span>
                          <Tag :color="statusTagType(item.status as string)">
                            {{ statusText(item.status as string) }}
                          </Tag>
                          <Tag
                            v-if="item.myRoleName"
                            :color="myRoleTagType(item.myRoleCode)"
                          >{{ item.myRoleName }}</Tag>
                        </div>
                      </div>
                      <div class="project-desc-row" :title="item.description || ''">
                        {{ item.description || '暂无描述' }}
                      </div>
                      <div class="project-stats-row">
                        <span class="metric-chip" :class="{ active: (item.apiTotal || 0) > 0 }">
                          接口 {{ item.apiTotal || 0 }}
                        </span>
                        <span class="metric-chip" :class="{ active: (item.uiTotal || 0) > 0 }">
                          UI {{ item.uiTotal || 0 }}
                        </span>
                        <span class="metric-chip" :class="{ active: (item.planTotal || 0) > 0 }">
                          计划 {{ item.planTotal || 0 }}
                        </span>
                      </div>
                      <div class="grid-card-footer">
                        <span class="creator-line">
                          <PersonOutline class="creator-icon"/>
                          <span>{{ item.createUserName || '-' }}</span>
                          <Tag
                            v-if="superAdminIds.has(String(item.createUserId))"
                            color="error"
                          >超管</Tag>
                        </span>
                        <div class="project-action">
                          <Tooltip title="编辑">
                            <Button
                              v-permission="'project:update'"
                              type="text"
                              shape="circle"
                              size="small"
                              @click.stop="openEditProject(item)"
                            >
                              <template #icon>
                                <CreateOutline class="btn-icon"/>
                              </template>
                            </Button>
                          </Tooltip>
                          <Tooltip title="删除">
                            <Button
                              v-permission="PROJECT_DELETE"
                              type="text"
                              shape="circle"
                              size="small"
                              danger
                              @click.stop="handleDeleteProject(item)"
                            >
                              <template #icon>
                                <TrashOutline class="btn-icon"/>
                              </template>
                            </Button>
                          </Tooltip>
                          <Button
                            v-if="isProjectDisabled(item)"
                            size="small"
                            disabled
                          >
                            不可进入
                          </Button>
                          <Button
                            v-else
                            type="primary"
                            size="small"
                            @click.stop="enterProject(item)"
                          >
                            进入
                          </Button>
                        </div>
                      </div>
                    </div>
                  </Col>
                </Row>
              </div>

              <!-- 空状态：团队管理员 -->
              <div v-if="displayProjects.length === 0 && isTeamAdmin" class="project-empty">
                <Empty
                  :image="Empty.PRESENTED_IMAGE_SIMPLE"
                  :description="
                    projectKeyword || projectStatusFilter !== 'all'
                      ? '没有匹配的项目'
                      : '暂无项目，创建一个开始管理吧'
                  "
                />
                <Button
                  v-if="!projectKeyword && projectStatusFilter === 'all'"
                  v-permission="'project:create'"
                  type="primary"
                  @click="openCreateProject"
                >
                  <template #icon>
                    <AddOutline class="btn-icon"/>
                  </template>
                  创建第一个项目
                </Button>
              </div>

              <!-- 空状态：普通成员 -->
              <div v-if="displayProjects.length === 0 && !isTeamAdmin" class="project-empty">
                <Empty
                  :image="Empty.PRESENTED_IMAGE_SIMPLE"
                  :description="
                    projectKeyword || projectStatusFilter !== 'all'
                      ? '没有匹配的项目'
                      : '暂无项目权限，请联系团队管理员分配项目角色'
                  "
                />
              </div>
            </template>
          </TabPane>

          <TabPane key="members" tab="团队成员">
            <UserManager :embedded-in-workspace="true"/>
          </TabPane>

          <TabPane v-if="canViewAdminTabs" key="roles" tab="角色权限">
            <RoleManager :embedded-in-workspace="true"/>
          </TabPane>

          <TabPane v-if="canViewAdminTabs" key="settings" tab="团队设置">
            <TeamSetting :embedded-in-workspace="true"/>
          </TabPane>
        </Tabs>
      </Card>

      <!-- 右侧团队信息 -->
      <div class="overview-sider">
        <div class="overview-inner">
          <!-- 团队卡 -->
          <Card class="overview-card">
            <div class="team-card-header">
              <div class="team-icon" :style="getTeamIconStyle(teamStore.teamName)">
                {{ (teamStore.teamName || 'T').charAt(0) }}
              </div>
              <div class="team-card-title">
                <div class="overview-team-name">{{ teamStore.teamName || '-' }}</div>
                <Tag v-if="isSuperAdmin" color="error">超级管理员</Tag>
                <Tag v-else-if="isTeamManager" color="warning">团队管理员</Tag>
                <Tag v-else color="processing">成员</Tag>
              </div>
            </div>
            <Descriptions class="overview-descriptions" :column="1" size="small">
              <DescriptionsItem label="成员数">
                {{ currentTeamInfo?.teamNumber ?? '-' }}
              </DescriptionsItem>
              <DescriptionsItem label="项目数">
                {{ currentTeamProjectCount }}
              </DescriptionsItem>
              <DescriptionsItem label="创建时间">
                {{ formatDate(currentTeamInfo?.createdAt) }}
              </DescriptionsItem>
            </Descriptions>
          </Card>

          <!-- 团队成员卡 -->
          <Card class="overview-card members-card">
            <div class="members-card-header">
              <span class="members-card-title">团队成员</span>
              <Button type="link" size="small" @click="activeTab = 'members'">邀请</Button>
            </div>
            <AvatarGroup v-if="teamMembers.length > 0" :max="{ count: 8 }" :size="32">
              <Avatar
                v-for="m in teamMembers"
                :key="m.userId"
                :style="{ background: getMemberColor(m.nickname || m.username) }"
              >
                {{ (m.nickname || m.username || 'U').charAt(0) }}
              </Avatar>
            </AvatarGroup>
            <div class="members-count">共 {{ teamMembers.length }} 名成员</div>
          </Card>

          <!-- 团队设置快捷入口 -->
          <Button v-if="canViewAdminTabs" block @click="activeTab = 'settings'">
            <template #icon>
              <SettingsOutline class="btn-icon"/>
            </template>
            团队设置
          </Button>
        </div>
      </div>
    </div>

    <!-- 创建/编辑项目弹窗 -->
    <Modal
      :open="projectFormVisible"
      title="新建项目"
      :mask-closable="true"
      :confirm-loading="projectSubmitting"
      ok-text="确定"
      cancel-text="取消"
      destroy-on-hidden
      @ok="handleProjectSubmit"
      @cancel="projectFormVisible = false"
    >
      <Form
        ref="projectFormRef"
        :model="editingProject"
        layout="horizontal"
        label-align="start"
        :label-col="{ style: { width: '90px' } }"
      >
        <FormItem
          label="项目名称"
          name="projectName"
          :rules="projectNameRules"
        >
          <Input
            v-model:value="editingProject.projectName"
            placeholder="请输入项目名称"
          />
        </FormItem>
        <FormItem label="项目描述" name="description">
          <TextArea
            v-model:value="editingProject.description"
            placeholder="请输入项目描述"
          />
        </FormItem>
        <FormItem
          v-if="isSuperAdmin"
          label="项目管理员"
          name="ownerId"
        >
          <Select
            v-model:value="editingProject.ownerId"
            placeholder="从团队成员中选择项目管理员"
            :options="teamMemberSelectOptions"
          />
        </FormItem>
      </Form>
    </Modal>

    <!-- 创建团队弹窗（仅超管可见入口） -->
    <CreateTeamModal v-model:visible="teamFormVisible" @success="loadTeams"/>

    <!-- 项目概览页同款编辑项目弹窗 -->
    <ProjectForm
      v-model:visible="projectEditFormVisible"
      :project="projectEditFormProject"
      :can-manage-owner="isSuperAdmin || isTeamManager"
      @success="handleProjectEditSuccess"
    />
  </div>
</template>

<script setup lang="ts">
  import { computed, onMounted, ref, watch } from 'vue';
  import { useRouter } from 'vue-router';
  import {
    AddOutline,
    AppsOutline,
    CheckmarkCircleOutline,
    CreateOutline,
    ListOutline,
    PeopleOutline,
    PersonOutline,
    SettingsOutline,
    StopOutline,
    TrashOutline,
  } from '@vicons/ionicons5';
  import dayjs from 'dayjs';
  import {
    App,
    Avatar,
    AvatarGroup,
    Breadcrumb,
    BreadcrumbItem,
    Button,
    Card,
    Col,
    Descriptions,
    DescriptionsItem,
    Empty,
    Form,
    FormItem,
    Input,
    Modal,
    RadioButton,
    RadioGroup,
    Row,
    Select,
    Spin,
    TabPane,
    Tabs,
    Tag,
    TextArea,
    Tooltip,
  } from 'antdv-next';
  import type { FormInstance, Rule } from 'antdv-next';
  import useTeamStore from '@/store/modules/team';
  import {
    useProjectStore,
    usePermissionStore,
    useWorkspaceStore,
    useUserStore,
  } from '@/store';
  import useDataStore from '@/store/modules/nav';
  import useLoadState from '@/hooks/useLoadState';
  import LoadError from '@/components/load-error/index.vue';
  import { Project } from '@/types/domain/Project';
  import { Team } from '@/types/domain/Team';
  import { UserVO } from '@/types/vo/UserVO';
  import {
    getProjectListByTeamId,
    addProject,
    deleteProject,
    allProject,
  } from '@/api/MyApi/project';
  import { getTeamMembers, getTeamList } from '@/api/MyApi/team';
  import { getUserInfo, getUserList } from '@/api/MyApi/user';
  import UserManager from '../userManager/index.vue';
  import RoleManager from '../roleManager/index.vue';
  import TeamSetting from '../teamSetting/index.vue';
  import ProjectForm from '@/components/project-form/index.vue';
  import CreateTeamModal from '../components/CreateTeamModal.vue';
  import { PROJECT_DELETE } from '@/constants/permissions';

  const { message, modal } = App.useApp();
  const router = useRouter();
  const teamStore = useTeamStore();
  const projectStore = useProjectStore();
  const workspaceStore = useWorkspaceStore();
  const userStore = useUserStore();
  const permissionStore = usePermissionStore();
  const dataStore = useDataStore();

  const { loading, loadError, track } = useLoadState();
  const projectList = ref<Project[]>([]);
  const teamList = ref<Team[]>([]);
  const allProjectList = ref<Project[]>([]);
  const activeTab = ref('projects');

  // 是否是团队管理员（有创建项目权限）
  const isTeamAdmin = computed(() =>
    permissionStore.hasPermission('project:create')
  );

  // 项目列表最大高度自适应视口
  const projectListMaxHeight = 'calc(100vh - 430px)';

  // 是否拥有团队管理权限（成员/角色/设置入口）
  const isTeamManager = computed(() =>
    permissionStore.hasPermission('team:member:manage')
  );
  const canViewAdminTabs = computed(() => isTeamManager.value);

  const currentUserRole = ref('');
  const isSuperAdmin = computed(() => currentUserRole.value === 'super_admin');

  const goOverview = () => {
    router.push({ name: 'AdminOverview' });
  };

  const isManagedProject = (project: Project) => {
    if (isSuperAdmin.value) return true;
    return (
      project.createUserId &&
      String(project.createUserId) === String(userStore.id)
    );
  };

  const isProjectDisabled = (project: Project) => {
    return project.status === 'disabled' || project.status === 'SUSPENDED';
  };

  const projectStats = computed(() => {
    const total = projectList.value.length;
    const active = projectList.value.filter(
      (p) => p.status === 'normal' || p.status === 'ACTIVE'
    ).length;
    const suspended = projectList.value.filter(
      (p) => p.status === 'disabled' || p.status === 'SUSPENDED'
    ).length;
    const managed = projectList.value.filter((p) => isManagedProject(p)).length;
    return { total, active, suspended, managed };
  });

  const projectStatItems = computed(() => [
    {
      key: 'total',
      label: '项目总数',
      value: projectStats.value.total,
      color: '#2080f0',
      iconBg: '#e8f3fd',
      icon: AppsOutline,
    },
    {
      key: 'active',
      label: '正常',
      value: projectStats.value.active,
      color: '#18a058',
      iconBg: '#e8f7ef',
      icon: CheckmarkCircleOutline,
    },
    {
      key: 'suspended',
      label: '禁用',
      value: projectStats.value.suspended,
      color: '#f0a020',
      iconBg: '#fdf3e3',
      icon: StopOutline,
    },
    {
      key: 'managed',
      label: '我管理的',
      value: projectStats.value.managed,
      color: '#722ed1',
      iconBg: '#f5e8ff',
      icon: PeopleOutline,
    },
  ]);

  const projectCountByTeam = computed(() => {
    const map: Record<string, number> = {};
    allProjectList.value.forEach((p) => {
      const tid = String(p.teamId || '');
      if (!tid) return;
      map[tid] = (map[tid] || 0) + 1;
    });
    return map;
  });

  const teamListTitle = computed(() =>
    isSuperAdmin.value ? '所有团队' : '我加入的团队'
  );

  // 项目列表「我的角色」标签
  const myRoleTagType = (code?: string) => {
    switch (code) {
      case 'project_admin':
      case 'super_admin':
        return 'error';
      case 'team_admin':
        return 'default';
      case 'creator':
        return 'warning';
      default:
        return 'processing';
    }
  };

  // 我在各团队的角色标签（超管全局超管；团队管理员 = team.owner_id）
  const getMyRoleTag = (team: Team) => {
    if (isSuperAdmin.value) return { text: '超管', type: 'error' };
    if (
      team.manageable ||
      String(team.ownerId) === String(userStore.id)
    ) {
      return { text: '管理员', type: 'warning' };
    }
    return { text: '成员', type: 'processing' };
  };

  // 团队搜索
  const teamKeyword = ref('');
  const filteredTeamList = computed(() => {
    const kw = teamKeyword.value.trim().toLowerCase();
    if (!kw) return teamList.value;
    return teamList.value.filter((t) =>
      (t.teamName || '').toLowerCase().includes(kw)
    );
  });

  // 项目筛选 + 搜索 + 排序
  const projectStatusFilter = ref<'all' | 'normal' | 'disabled'>('all');
  const projectKeyword = ref('');
  const sortBy = ref<'updated' | 'name' | 'cases'>('updated');
  const sortOptions = [
    { label: '最近更新', value: 'updated' },
    { label: '名称', value: 'name' },
    { label: '用例数量', value: 'cases' },
  ];
  const viewMode = ref<'list' | 'grid'>('list');

  const displayProjects = computed(() => {
    const kw = projectKeyword.value.trim().toLowerCase();
    const list = projectList.value.filter((p) => {
      if (projectStatusFilter.value === 'normal' && isProjectDisabled(p)) return false;
      if (projectStatusFilter.value === 'disabled' && !isProjectDisabled(p)) return false;
      if (kw && !(p.projectName || '').toLowerCase().includes(kw)) return false;
      return true;
    });
    const sorted = [...list];
    if (sortBy.value === 'name') {
      sorted.sort((a, b) => (a.projectName || '').localeCompare(b.projectName || ''));
    } else if (sortBy.value === 'cases') {
      sorted.sort(
        (a, b) =>
          (b.apiTotal || 0) + (b.uiTotal || 0) - ((a.apiTotal || 0) + (a.uiTotal || 0))
      );
    } else {
      sorted.sort(
        (a, b) =>
          (dayjs(b.updatedAt || b.createdAt || 0).valueOf() || 0) -
          (dayjs(a.updatedAt || a.createdAt || 0).valueOf() || 0)
      );
    }
    return sorted;
  });

  // 超管 ID 集合（创建人/成员超管标签）
  const superAdminIds = ref<Set<string>>(new Set());
  const loadSuperAdmins = async () => {
    try {
      const res: any = await getUserList();
      if (res.code === 200 && Array.isArray(res.data)) {
        superAdminIds.value = new Set(
          res.data
            .filter((u: UserVO) => u.role === 'super_admin')
            .map((u: UserVO) => String(u.id))
        );
      }
    } catch (e) {
      console.error(e);
    }
  };

  const currentTeamInfo = computed(
    () =>
      teamList.value.find((t) => String(t.id) === String(teamStore.teamId)) ||
      null
  );

  const currentTeamProjectCount = computed(() => {
    const tid = String(teamStore.teamId || '');
    return tid ? projectCountByTeam.value[tid] || 0 : 0;
  });

  const loadCurrentUserRole = async () => {
    try {
      const res: any = await getUserInfo();
      if (res.code === 200 && res.data) {
        currentUserRole.value = res.data.role || '';
        userStore.setInfo(res.data);
      }
    } catch (e) {
      console.error('加载当前用户信息失败', e);
    }
  };

  // 团队成员（右栏成员卡 + 项目负责人选项）
  const teamMembers = ref<any[]>([]);
  const teamMemberSelectOptions = computed(() =>
    teamMembers.value
      .filter((m: any) => !m.superAdmin)
      .map((m: any) => ({ label: m.nickname || m.username, value: m.userId }))
  );

  const loadTeamMembers = async () => {
    if (!teamStore.teamId) {
      teamMembers.value = [];
      return;
    }
    try {
      const res: any = await getTeamMembers(teamStore.teamId);
      teamMembers.value = res.code === 200 && Array.isArray(res.data) ? res.data : [];
    } catch (e) {
      console.error(e);
      teamMembers.value = [];
    }
  };

  // 加载团队列表
  const loadTeams = async () => {
    try {
      const res: any = await getTeamList();
      if (res.code === 200 && Array.isArray(res.data)) {
        teamList.value = res.data;
      } else {
        teamList.value = [];
      }
    } catch (e) {
      console.error(e);
      teamList.value = [];
    }
  };

  // 加载全部项目（用于右栏/左侧团队项目数统计）
  const loadAllProjects = async () => {
    try {
      const res: any = await allProject();
      if (res.code === 200 && Array.isArray(res.data)) {
        allProjectList.value = res.data;
      } else {
        allProjectList.value = [];
      }
    } catch (e) {
      console.error(e);
      allProjectList.value = [];
    }
  };

  // 加载项目列表
  const loadProjects = async () => {
    if (!teamStore.teamId) {
      projectList.value = [];
      return;
    }
    const res: any = await track(getProjectListByTeamId(String(teamStore.teamId)));
    if (res?.code === 200 && Array.isArray(res.data)) {
      projectList.value = res.data;
    } else {
      projectList.value = [];
      if (res) loadError.value = true;
    }
  };

  // 切换团队
  const switchTeam = async (team: Team) => {
    if (!team.id || String(team.id) === String(teamStore.teamId)) return;
    await teamStore.setTeam(String(team.id), team.teamName || '');
    await dataStore.fetchData();
    activeTab.value = 'projects';
  };

  // 进入项目：创建/激活工作区标签页，启用左侧菜单
  const enterProject = async (project: Project) => {
    if (!project.id || isProjectDisabled(project)) return;
    projectStore.setProject(project.id, project.projectName);
    const targetRoute = {
      name: 'ProjectInfo',
      query: { projectId: String(project.id) },
    };
    workspaceStore.addTab({
      teamId: Number(teamStore.teamId),
      teamName: teamStore.teamName || '',
      projectId: project.id,
      projectName: project.projectName,
      route: targetRoute,
    });
    router.push(targetRoute);
  };

  // 项目表单（工作台内新建/简单编辑）
  const projectFormVisible = ref(false);
  const projectSubmitting = ref(false);
  const projectFormRef = ref<FormInstance | null>(null);
  const editingProject = ref<Project>(new Project());
  const projectNameRules: Rule[] = [
    { required: true, message: '请输入项目名称', trigger: ['change', 'blur'] },
  ];

  // 项目概览页同款编辑弹窗
  const projectEditFormVisible = ref(false);
  const projectEditFormProject = ref<Project | null>(null);

  // 创建团队（弹窗逻辑在 CreateTeamModal 组件内）
  const teamFormVisible = ref(false);

  const openCreateTeam = () => {
    teamFormVisible.value = true;
  };

  const openCreateProject = () => {
    editingProject.value = new Project();
    if (isSuperAdmin.value) {
      loadTeamMembers();
    }
    projectFormVisible.value = true;
  };

  const openEditProject = (project: Project) => {
    projectEditFormProject.value = project;
    projectEditFormVisible.value = true;
  };

  const handleProjectEditSuccess = async () => {
    await loadProjects();
    await loadAllProjects();
  };

  const handleDeleteProject = (project: Project) => {
    if (!project.id) {
      message.warning('项目信息异常，无法删除');
      return;
    }
    modal.warning({
      title: '确认删除项目',
      content: `删除项目 "${project.projectName}" 后，项目下的需求、用例、BUG、自动化场景等数据将不再可见。是否确认删除？`,
      okText: '确认删除',
      cancelText: '取消',
      onOk: async () => {
        try {
          const res: any = await deleteProject(project.id as number);
          if (res.code === 200) {
            message.success('项目已删除');
            if (String(project.id) === String(projectStore.projectId)) {
              projectStore.clearProject();
            }
            await loadProjects();
            await loadAllProjects();
            await dataStore.fetchData();
          }
        } catch (e) {
          console.error(e);
        }
      },
    });
  };

  // 新建项目（编辑走 ProjectForm 组件，openEditProject）
  const handleProjectSubmit = async () => {
    try {
      await projectFormRef.value?.validate();
    } catch {
      return;
    }
    projectSubmitting.value = true;
    try {
      editingProject.value.teamId = String(teamStore.teamId || '');
      const res: any = await addProject(editingProject.value);
      if (res.code === 200 || res.data) {
        message.success('创建成功');
        projectFormVisible.value = false;
        await loadProjects();
        await loadAllProjects();
      } else {
        message.error(res.msg || '操作失败');
      }
    } catch (e) {
      console.error(e);
      message.error('操作失败');
    } finally {
      projectSubmitting.value = false;
    }
  };

  // 状态显示
  const statusTagType = (status?: string) => {
    const map: Record<string, string> = {
      normal: 'success',
      ACTIVE: 'success',
      COMPLETED: 'processing',
      disabled: 'error',
      SUSPENDED: 'warning',
    };
    return map[status || ''] || 'default';
  };

  const statusText = (status?: string) => {
    const map: Record<string, string> = {
      normal: '正常',
      ACTIVE: '正常',
      COMPLETED: '已完成',
      disabled: '禁用',
      SUSPENDED: '禁用',
    };
    return map[status || ''] || status || '-';
  };

  const formatDate = (date?: Date | string) => {
    if (!date) return '-';
    return dayjs(date).format('YYYY-MM-DD');
  };

  const iconColors = [
    { bg: '#e8f7ef', color: '#18a058' },
    { bg: '#e8f3fd', color: '#2080f0' },
    { bg: '#fdf3e3', color: '#f0a020' },
    { bg: '#fce8ec', color: '#d03050' },
    { bg: '#f5e8ff', color: '#722ed1' },
  ];

  const getProjectIconStyle = (name?: string) => {
    const style = iconColors[(name || '').length % iconColors.length];
    return { background: style.bg, color: style.color };
  };

  const getTeamIconStyle = (name?: string | null) => {
    const style = iconColors[((name || '').charCodeAt(0) || 0) % iconColors.length];
    return { background: style.bg, color: style.color };
  };

  const memberColors = ['#18a058', '#2080f0', '#f0a020', '#722ed1', '#14c9c9', '#d03050'];
  const getMemberColor = (name?: string) => {
    if (!name) return memberColors[0];
    return memberColors[name.charCodeAt(0) % memberColors.length];
  };

  watch(
    () => teamStore.teamId,
    () => {
      loadProjects();
      loadTeamMembers();
    }
  );

  const recoverTeamContext = async () => {
    if (teamStore.teamId) return;
    const active = workspaceStore.activeTab;
    if (active?.teamId) {
      await teamStore.setTeam(
        String(active.teamId),
        active.teamName || ''
      );
      await dataStore.fetchData();
      return;
    }
    try {
      const { data } = await getTeamList();
      const first = (data || [])[0];
      if (first?.id) {
        await teamStore.setTeam(String(first.id), first.teamName || '');
        await dataStore.fetchData();
      }
    } catch (e) {
      console.error('恢复团队上下文失败', e);
    }
  };

  onMounted(async () => {
    // recoverTeamContext 若切换了 teamId，watch 会触发 loadProjects/loadTeamMembers；
    // 仅在 teamId 未变化时手动加载，避免双请求
    const hadTeam = !!teamStore.teamId;
    await recoverTeamContext();
    loadCurrentUserRole();
    loadSuperAdmins();
    await loadTeams();
    await loadAllProjects();
    if (hadTeam || !teamStore.teamId) {
      loadProjects();
      loadTeamMembers();
    }
  });
</script>

<style scoped lang="less">
  .team-workspace {
    display: flex;
    flex-direction: column;
    padding: 0 20px 20px;
    background: #f5f6f7;
    height: calc(100vh - 64px - 20px);
    overflow: hidden;
  }

  /* 吸顶半透明面包屑栏 */
  .breadcrumb-bar {
    position: sticky;
    top: 0;
    z-index: 10;
    flex-shrink: 0;
    padding: 12px 4px;
    background: rgba(245, 246, 247, 0.85);
    backdrop-filter: blur(8px);

    .crumb-link {
      color: var(--color-text-2);
      cursor: pointer;

      &:hover {
        color: var(--color-primary-6);
      }
    }
  }

  .workspace-layout {
    display: flex;
    flex: 1;
    min-height: 0;
    gap: 12px;
  }

  .team-sider {
    width: 240px;
    flex-shrink: 0;
    height: 100%;
    overflow: hidden;
    background: var(--color-bg-2);
  }

  .overview-sider {
    width: 288px;
    flex-shrink: 0;
    height: 100%;
    overflow-y: auto;
    background: var(--color-bg-2);
  }

  .sider-inner {
    height: 100%;
    display: flex;
    flex-direction: column;
    overflow: hidden;
    padding: 16px 12px 12px;
  }

  .team-search {
    margin-bottom: 12px;
    flex-shrink: 0;
  }

  .team-list {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
  }

  .sider-header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 0 4px 12px;
    flex-shrink: 0;
  }

  .sider-title {
    font-size: 15px;
    font-weight: 600;
    color: var(--color-text-1);
  }

  .team-item {
    display: flex;
    align-items: center;
    gap: 10px;
    padding: 10px 8px;
    border-radius: 8px;
    cursor: pointer;
    transition: all 0.2s ease;

    &:hover {
      background: var(--color-fill-2);
    }

    &:focus-visible {
      outline: 2px solid var(--color-primary-6);
      outline-offset: -2px;
      background: var(--color-fill-2);
    }

    &.active {
      background: var(--color-primary-light-1);
      border-color: var(--color-primary-6);

      .team-item-name {
        color: var(--color-primary-6);
      }
    }

    &.disabled {
      opacity: 0.6;
    }

    & + .team-item {
      margin-top: 4px;
    }
  }

  .team-role-tag {
    flex-shrink: 0;
  }

  .team-empty {
    flex: 1;
    display: flex;
    align-items: center;
    justify-content: center;
    min-height: 120px;
  }

  .team-icon {
    width: 40px;
    height: 40px;
    border-radius: 10px;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 16px;
    font-weight: 600;
    flex-shrink: 0;
  }

  .team-item-info {
    flex: 1;
    min-width: 0;
  }

  .team-item-name {
    font-size: 14px;
    font-weight: 500;
    color: var(--color-text-1);
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .team-item-meta {
    font-size: 12px;
    color: var(--color-text-3);
    margin-top: 2px;
  }

  .workspace-content {
    flex: 1;
    min-width: 0;
    height: 100%;
    overflow: hidden;

    :deep(.ant-card-body) {
      display: flex;
      flex-direction: column;
      height: 100%;
      min-height: 0;
      padding: 16px;
    }
  }

  .project-toolbar {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin: 16px 0 12px;
    flex-wrap: wrap;
    gap: 12px;

    .toolbar-left,
    .toolbar-right {
      display: flex;
      align-items: center;
      gap: 10px;
      flex-wrap: wrap;
    }

    .toolbar-count {
      font-size: 13px;
      color: var(--color-text-3);

      b {
        color: var(--color-primary-6);
        font-size: 15px;
      }
    }
  }

  .overview-inner {
    padding: 16px;
    display: flex;
    flex-direction: column;
    gap: 16px;

    :deep(.ant-card-body) {
      padding: 20px;
    }
  }

  .team-card-header {
    display: flex;
    align-items: center;
    gap: 12px;
    margin-bottom: 16px;
  }

  .team-card-title {
    min-width: 0;
  }

  .overview-team-name {
    font-size: 16px;
    font-weight: 600;
    color: var(--color-text-1);
    margin-bottom: 4px;
    word-break: break-all;
  }

  .members-card {
    .members-card-header {
      display: flex;
      align-items: center;
      justify-content: space-between;
      margin-bottom: 12px;
    }

    .members-card-title {
      font-size: 14px;
      font-weight: 600;
      color: var(--color-text-1);
    }

    .members-count {
      font-size: 12px;
      color: var(--color-text-3);
      margin-top: 10px;
    }
  }

  .workspace-tabs {
    flex: 1;
    min-height: 0;

    :deep(.ant-tabs-content-holder) {
      flex: 1;
      min-height: 0;
    }

    :deep(.ant-tabs-content) {
      height: 100%;
      padding-top: 4px;
    }

    :deep(.ant-tabs-tabpane) {
      height: 100%;
    }
  }

  /* 项目指标条：轻量卡 */
  .stats-grid {
    width: 100%;

    .stat-card {
      display: flex;
      align-items: center;
      gap: 14px;
      padding: 14px 18px;
      border-radius: 10px;
      background: var(--color-bg-2);
      border: 1px solid var(--color-border-2);
      transition: box-shadow 0.2s ease;

      &:hover {
        box-shadow: 0 4px 12px rgba(0, 0, 0, 0.08);
      }
    }

    .stat-card-icon {
      width: 40px;
      height: 40px;
      border-radius: 10px;
      display: flex;
      align-items: center;
      justify-content: center;
      font-size: 20px;
      flex-shrink: 0;
    }

    .stat-card-info {
      min-width: 0;
    }

    .stat-card-num {
      font-size: 22px;
      font-weight: 700;
      line-height: 1.2;
      color: var(--color-text-1);
    }

    .stat-card-label {
      font-size: 12px;
      color: var(--color-text-3);
      margin-top: 2px;
      white-space: nowrap;
    }
  }

  .stat-icon {
    width: 20px;
    height: 20px;
  }

  .workspace-loading {
    width: 100%;
    padding-top: 120px;
  }

  .project-empty {
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 12px;
    margin-top: 120px;
  }

  .project-list {
    max-height: v-bind(projectListMaxHeight);
    overflow-y: auto;
    border: 1px solid var(--color-border-2);
    border-radius: 8px;
    background: var(--color-bg-2);
  }

  .project-row {
    transition: background 0.2s ease;

    & + .project-row {
      border-top: 1px solid var(--color-border-2);
    }

    &:hover {
      background: var(--color-fill-1);
    }

    &.disabled {
      opacity: 0.6;
      cursor: not-allowed;

      &:hover {
        background: transparent;
      }
    }
  }

  /* 横向行布局：图标 | 主信息(自适应) | 操作 */
  .project-item-body {
    display: flex;
    align-items: center;
    gap: 12px;
    width: 100%;
    padding: 12px;
  }

  .project-icon {
    width: 40px;
    height: 40px;
    border-radius: 8px;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 16px;
    font-weight: 600;
    flex-shrink: 0;
    align-self: flex-start;
  }

  .project-main {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
    gap: 6px;
  }

  .project-title-row {
    display: flex;
    align-items: center;
    gap: 8px;
    min-width: 0;
    flex-wrap: wrap;
  }

  .project-name-text {
    font-size: 14px;
    font-weight: 600;
    color: var(--color-text-1);
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    max-width: 260px;
  }

  .creator-line {
    display: inline-flex;
    align-items: center;
    gap: 4px;
    font-size: 12px;
    color: var(--color-text-3);
    flex-shrink: 0;
  }

  .creator-icon {
    width: 12px;
    height: 12px;
  }

  .project-desc-row {
    font-size: 12px;
    color: var(--color-text-2);
    line-height: 1.4;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    max-width: 100%;
  }

  .project-stats-row {
    display: flex;
    align-items: center;
    gap: 8px;
  }

  /* 指标 chip：有数值高亮，为 0 置灰 */
  .metric-chip {
    display: inline-flex;
    align-items: center;
    font-size: 12px;
    padding: 1px 8px;
    border-radius: 10px;
    background: var(--color-fill-2);
    color: var(--color-text-3);

    &.active {
      background: var(--color-primary-light-1);
      color: var(--color-primary-6);
      font-weight: 600;
    }
  }

  .project-action {
    flex-shrink: 0;
    align-self: center;
    display: flex;
    flex-direction: row;
    align-items: center;
    gap: 4px;
  }

  /* 网格视图 */
  .project-grid-wrap {
    max-height: v-bind(projectListMaxHeight);
    overflow-y: auto;
    padding-right: 4px;
  }

  .project-grid-card {
    border: 1px solid var(--color-border-2);
    border-radius: 10px;
    padding: 16px;
    background: var(--color-bg-2);
    display: flex;
    flex-direction: column;
    gap: 10px;
    transition: box-shadow 0.2s ease, transform 0.2s ease;

    &:hover {
      box-shadow: 0 4px 12px rgba(0, 0, 0, 0.08);
      transform: translateY(-2px);
    }

    &.disabled {
      opacity: 0.6;
    }
  }

  .grid-card-header {
    display: flex;
    align-items: center;
    gap: 10px;
  }

  .grid-card-title {
    display: flex;
    align-items: center;
    gap: 8px;
    min-width: 0;
  }

  .grid-card-footer {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 8px;
    padding-top: 10px;
    border-top: 1px solid var(--color-border-2);
  }

  .btn-icon {
    width: 1em;
    height: 1em;
  }

  /* 响应式：xl 以下隐藏右栏，lg 以下隐藏左栏 */
  @media (max-width: 1199px) {
    .overview-sider {
      display: none;
    }
  }

  @media (max-width: 991px) {
    .team-sider {
      display: none;
    }
  }
</style>
