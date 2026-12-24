<template>
  <div class="project-page-root">
  <div class="project-page-scroll" style="height: var(--page-container-height, calc(100vh - 60px)); overflow-y: auto;">
    <!-- 空状态 -->
    <ProjectWelcome
      v-if="!currentProject?.id"
      :back-label="backLabel"
      @create="handleCreateOrUpdateProject(null)"
      @back="goBackToList"
    />

  <!-- 有项目状态 -->
  <div v-else class="project-overview">
    <Breadcrumb :items="['menu.project']"/>

    <ProjectWelcome variant="banner" :user-name="displayUserName"/>

    <Card class="recorder-guide-inline-card" size="small" variant="borderless">
      <RecorderGuideContent horizontal />
    </Card>

    <Card class="project-content" variant="borderless">
      <template #title>
        <div class="project-title-row">
          <span>{{ currentProject.projectName }}</span>
          <Tag :color="statusTagType(currentProject.status as string)">
            {{ statusText(currentProject.status as string) }}
          </Tag>
        </div>
      </template>
      <template #extra>
        <Button type="text" @click="goBackToList">
          <template #icon>
            <ArrowBackOutline style="width: 16px; height: 16px;"/>
          </template>
          {{ backLabel }}
        </Button>
      </template>
      <Tabs v-model:active-key="activeTab" class="project-tabs">
        <!-- Tab 1: 质量管理 -->
        <TabPane key="qa" tab="质量管理">
          <Spin v-if="qaLoading" size="large" style="display: block; padding: 60px 0;"/>
          <LoadError v-else-if="qaLoadError" @retry="loadQaOverview"/>
          <div v-else class="qa-tab-body">
            <!-- QA 核心指标卡片 -->
            <Row :gutter="[12, 12]">
              <Col :xs="12" :lg="6">
                <Card class="qa-stat-card" hoverable role="button" tabindex="0" @click="goToQa('Requirement')" @keydown.enter="goToQa('Requirement')">
                  <div class="qa-stat-icon" style="background: #e8f3fd; color: #2080f0;">
                    <ListOutline style="width: 16px; height: 16px;"/>
                  </div>
                  <div class="qa-stat-num">{{ qaOverview.reqTotal || 0 }}</div>
                  <div class="qa-stat-label">需求总数</div>
                </Card>
              </Col>
              <Col :xs="12" :lg="6">
                <Card class="qa-stat-card" hoverable role="button" tabindex="0" @click="goToQa('TestCase')" @keydown.enter="goToQa('TestCase')">
                  <div class="qa-stat-icon" style="background: #e8f7ef; color: #18a058;">
                    <CheckmarkCircleOutline style="width: 16px; height: 16px;"/>
                  </div>
                  <div class="qa-stat-num">{{ qaOverview.caseTotal || 0 }}</div>
                  <div class="qa-stat-label">用例总数</div>
                </Card>
              </Col>
              <Col :xs="12" :lg="6">
                <Card class="qa-stat-card" hoverable role="button" tabindex="0" @click="goToQa('Bug')" @keydown.enter="goToQa('Bug')">
                  <div class="qa-stat-icon" style="background: #fce8ec; color: #d03050;">
                    <BugOutline style="width: 16px; height: 16px;"/>
                  </div>
                  <div class="qa-stat-num">
                    {{ qaOverview.bugTotal || 0 }}
                    <Tag v-if="qaOverview.openBugTotal > 0" color="error" style="margin-left: 6px;">未关闭 {{ qaOverview.openBugTotal }}</Tag>
                  </div>
                  <div class="qa-stat-label">BUG 总数</div>
                </Card>
              </Col>
              <Col :xs="12" :lg="6">
                <Card class="qa-stat-card" hoverable role="button" tabindex="0" @click="goToQa('TestPlan')" @keydown.enter="goToQa('TestPlan')">
                  <div class="qa-stat-icon" style="background: #fdf3e3; color: #f0a020;">
                    <CalendarOutline style="width: 16px; height: 16px;"/>
                  </div>
                  <div class="qa-stat-num">{{ qaOverview.planTotal || 0 }}</div>
                  <div class="qa-stat-label">测试计划</div>
                </Card>
              </Col>
            </Row>

            <!-- BUG 图表 -->
            <Row :gutter="[12, 12]" style="margin-top: 12px;">
              <Col :xs="24" :lg="12">
                <Card class="chart-card" title="BUG 严重程度分布">
                  <Chart :options="qaBugSeverityOption" height="220px"/>
                </Card>
              </Col>
              <Col :xs="24" :lg="12">
                <Card class="chart-card" title="BUG 状态分布">
                  <Chart :options="qaBugStatusOption" height="220px"/>
                </Card>
              </Col>
            </Row>

            <!-- 最近动态 -->
            <Row :gutter="[12, 12]" style="margin-top: 12px;">
              <Col :xs="24" :lg="12">
                <Card class="qa-recent-card" title="最近 BUG">
                  <template #extra>
                    <Button type="link" size="small" @click="goToQa('Bug')">查看全部</Button>
                  </template>
                  <Empty v-if="!qaOverview.recentBugs?.length" :image="Empty.PRESENTED_IMAGE_SIMPLE" description="暂无 BUG"/>
                  <div v-else class="qa-recent-list">
                    <div
                        v-for="bug in qaOverview.recentBugs"
                        :key="bug.id"
                        class="qa-recent-item"
                        role="button"
                        tabindex="0"
                        @click="router.push({ name: 'Bug', query: { highlight: bug.id } })"
                        @keydown.enter="router.push({ name: 'Bug', query: { highlight: bug.id } })"
                    >
                      <div class="qa-recent-line">
                        <Tag :color="severityTagType(bug.severity)">{{ severityLabel(bug.severity) }}</Tag>
                        <Tag :color="bugStatusTagType(bug.status)" style="margin-left: 4px;">{{ bugStatusLabel(bug.status) }}</Tag>
                        <span class="qa-recent-code">{{ bug.bugCode }}</span>
                      </div>
                      <div class="qa-recent-title">{{ bug.title }}</div>
                      <div class="qa-recent-meta">{{ bug.reporterName }} · {{ formatDate(bug.createTime) }}</div>
                    </div>
                  </div>
                </Card>
              </Col>
              <Col :xs="24" :lg="12">
                <Card class="qa-recent-card" title="最近需求">
                  <template #extra>
                    <Button type="link" size="small" @click="goToQa('Requirement')">查看全部</Button>
                  </template>
                  <Empty v-if="!qaOverview.recentRequirements?.length" :image="Empty.PRESENTED_IMAGE_SIMPLE" description="暂无需求"/>
                  <div v-else class="qa-recent-list">
                    <div
                        v-for="req in qaOverview.recentRequirements"
                        :key="req.id"
                        class="qa-recent-item"
                        role="button"
                        tabindex="0"
                        @click="router.push({ name: 'Requirement', query: { highlight: req.id } })"
                        @keydown.enter="router.push({ name: 'Requirement', query: { highlight: req.id } })"
                    >
                      <div class="qa-recent-line">
                        <Tag :color="reqPriorityTagType(req.priority)">{{ req.priority }}</Tag>
                        <Tag :color="reqStatusTagType(req.status)" style="margin-left: 4px;">{{ reqStatusLabel(req.status) }}</Tag>
                        <span class="qa-recent-code">{{ req.reqCode }}</span>
                      </div>
                      <div class="qa-recent-title">{{ req.title }}</div>
                      <div class="qa-recent-meta">{{ formatDate(req.createTime) }}</div>
                    </div>
                  </div>
                </Card>
              </Col>
            </Row>

            <!-- 最近测试计划 -->
            <Card class="qa-plan-card" title="最近测试计划" style="margin-top: 12px;">
              <template #extra>
                <Button type="link" size="small" @click="goToQa('TestPlan')">查看全部</Button>
              </template>
              <Empty v-if="!qaOverview.recentPlans?.length" :image="Empty.PRESENTED_IMAGE_SIMPLE" description="暂无测试计划"/>
              <div v-else class="qa-plan-list">
                <div
                    v-for="plan in qaOverview.recentPlans"
                    :key="plan.id"
                    class="qa-plan-item"
                    role="button"
                    tabindex="0"
                    @click="router.push({ name: 'TestPlanDetail', params: { planId: plan.id } })"
                    @keydown.enter="router.push({ name: 'TestPlanDetail', params: { planId: plan.id } })"
                >
                  <div class="qa-plan-info">
                    <div class="qa-plan-name">{{ plan.planName }}</div>
                    <div class="qa-plan-meta">
                      <Tag :color="planStatusTagType(plan.status)">{{ planStatusLabel(plan.status) }}</Tag>
                      <span style="margin-left: 8px; color: var(--ant-color-text-tertiary);">{{ plan.caseTotal }} 条用例 · 执行率 {{ plan.executeRate }}%</span>
                    </div>
                  </div>
                  <div class="qa-plan-progress">
                    <div class="qa-plan-bar-bg">
                      <div
                          class="qa-plan-bar-pass"
                          :style="{ width: (plan.caseTotal > 0 ? (plan.pass / plan.caseTotal * 100) : 0) + '%' }"
                      />
                      <div
                          class="qa-plan-bar-fail"
                          :style="{ width: (plan.caseTotal > 0 ? (plan.fail / plan.caseTotal * 100) : 0) + '%', left: (plan.caseTotal > 0 ? (plan.pass / plan.caseTotal * 100) : 0) + '%' }"
                      />
                    </div>
                    <div class="qa-plan-legend">
                      <span><span class="dot pass"></span>通过 {{ plan.pass || 0 }}</span>
                      <span><span class="dot fail"></span>失败 {{ plan.fail || 0 }}</span>
                      <span><span class="dot block"></span>阻塞 {{ plan.block || 0 }}</span>
                      <span><span class="dot unexec"></span>未执行 {{ plan.unexec || 0 }}</span>
                    </div>
                  </div>
                </div>
              </div>
            </Card>
          </div>
        </TabPane>

        <!-- Tab 2: 自动化测试 -->
        <TabPane key="auto" tab="自动化测试">
          <Spin v-if="autoLoading || (!autoLoaded && !autoLoadError)" size="large" style="display: block; padding: 60px 0;"/>
          <LoadError v-else-if="autoLoadError" @retry="loadAutoOverview"/>
          <div v-else class="auto-tab-body">
            <!-- 核心自动化指标栏：6 列 -->
            <div class="auto-metrics-grid">
              <Card
                v-for="stat in autoStatistics"
                :key="stat.key"
                class="auto-metric-card"
                :class="[`metric-${stat.key}`]"
                hoverable
                role="button"
                tabindex="0"
                @click="handleMetricClick(stat)"
                @keydown.enter="handleMetricClick(stat)"
              >
                <div class="metric-card-inner">
                  <div class="metric-icon" :style="{ background: stat.iconBg, color: stat.iconColor }">
                    <component :is="stat.icon" style="width: 18px; height: 18px;"/>
                  </div>
                  <div class="metric-content">
                    <div class="metric-title">{{ stat.title }}</div>
                    <div class="metric-value" :style="{ color: stat.color }">
                      <template v-if="stat.type === 'percent'">
                        {{ stat.value }}<span class="metric-unit">%</span>
                      </template>
                      <template v-else>
                        <span class="metric-number">{{ stat.value.toLocaleString() }}</span>
                      </template>
                    </div>
                  </div>
                </div>
              </Card>
            </div>

            <!-- 中间黄金双面板：7 : 3 -->
            <div class="auto-middle-grid">
              <!-- 左侧：7 天执行趋势 -->
              <Card class="chart-card trend-card" title="运行执行趋势（近 7 天）">
                <div class="trend-chart">
                  <Chart :options="sevenDayTrendOption" height="100%"/>
                </div>
              </Card>

              <!-- 右侧：实时运行队列 -->
              <Card class="queue-card" title="实时运行队列">
                <div class="queue-body">
                  <Empty
                    v-if="!runningQueue.length"
                    :image="Empty.PRESENTED_IMAGE_SIMPLE"
                    description="暂无运行中任务"
                    style="padding: 24px 0;"
                  />
                  <div v-else class="queue-list">
                    <div
                      v-for="item in runningQueue"
                      :key="item.id"
                      class="queue-item"
                    >
                      <div class="queue-item-header">
                        <div class="queue-item-title" :title="item.reportName">
                          {{ item.reportName }}
                        </div>
                        <Tag
                          :color="item.reportCategory === 'API' ? 'success' : 'processing'"
                        >
                          {{ item.reportCategory || 'UI' }}
                        </Tag>
                      </div>
                      <div class="queue-item-plan" :title="item.planName">{{ item.planName }}</div>
                      <div class="queue-progress-wrap">
                        <Progress
                          class="queue-progress"
                          type="line"
                          :percent="Math.min(100, Math.max(0, item.progress))"
                          stroke-color="#18a058"
                          rail-color="#e8f7ef"
                          :size="{ height: 6 }"
                          :show-info="false"
                        />
                        <span class="queue-progress-text breathing">{{ item.progress }}% 执行中</span>
                      </div>
                      <div class="queue-actions">
                        <Popconfirm
                          :title="`确定中断「${item.reportName || item.planName}」的运行吗？`"
                          ok-text="中断"
                          cancel-text="取消"
                          @confirm="killRunningTask(item)"
                        >
                          <Button
                            danger
                            type="primary"
                            shape="circle"
                            size="small"
                            class="queue-kill-btn"
                            aria-label="中断运行"
                            @click.stop
                          >
                            <template #icon>
                              <StopOutline style="width: 14px; height: 14px;"/>
                            </template>
                          </Button>
                        </Popconfirm>
                      </div>
                    </div>
                  </div>
                </div>
              </Card>
            </div>

            <!-- 底部面板：5 : 5 -->
            <Row :gutter="[12, 12]" align="stretch" class="auto-bottom-grid">
              <!-- 左侧：自动化资产及类型分布 -->
              <Col :xs="24" :lg="12">
                <Card class="chart-card asset-card" title="自动化资产及类型分布">
                  <div class="asset-card-body">
                    <div class="asset-donut">
                      <Chart :options="assetDonutOption" height="200px"/>
                      <div class="asset-donut-center">
                        <div class="asset-donut-total">
                          {{ assetHoverIndex === 0 ? (autoOverview.uiSceneCount || 0) : assetHoverIndex === 1 ? (autoOverview.apiSceneCount || 0) : assetTotal }}
                        </div>
                        <div class="asset-donut-label">
                          {{ assetHoverIndex === 0 ? `占比 ${uiScenePercent}%` : assetHoverIndex === 1 ? `占比 ${apiScenePercent}%` : '资产总数' }}
                        </div>
                      </div>
                    </div>
                    <div class="asset-legend">
                      <div
                        class="asset-legend-item"
                        :class="{ active: assetHoverIndex === 0 }"
                        @mouseenter="assetHoverIndex = 0"
                        @mouseleave="assetHoverIndex = -1"
                      >
                        <div class="asset-legend-bar">
                          <div class="asset-legend-fill" :style="{ transform: 'scaleX(' + uiScenePercent / 100 + ')', background: '#2080f0' }"/>
                        </div>
                        <div class="asset-legend-meta">
                          <span class="asset-legend-dot" style="background: #2080f0;"/>
                          <span class="asset-legend-name">UI 场景</span>
                          <span class="asset-legend-count">{{ autoOverview.uiSceneCount || 0 }}</span>
                          <span class="asset-legend-percent">{{ uiScenePercent }}%</span>
                        </div>
                      </div>
                      <div
                        class="asset-legend-item"
                        :class="{ active: assetHoverIndex === 1 }"
                        @mouseenter="assetHoverIndex = 1"
                        @mouseleave="assetHoverIndex = -1"
                      >
                        <div class="asset-legend-bar">
                          <div class="asset-legend-fill" :style="{ transform: 'scaleX(' + apiScenePercent / 100 + ')', background: '#18a058' }"/>
                        </div>
                        <div class="asset-legend-meta">
                          <span class="asset-legend-dot" style="background: #18a058;"/>
                          <span class="asset-legend-name">API 场景</span>
                          <span class="asset-legend-count">{{ autoOverview.apiSceneCount || 0 }}</span>
                          <span class="asset-legend-percent">{{ apiScenePercent }}%</span>
                        </div>
                      </div>
                    </div>
                  </div>
                </Card>
              </Col>

              <!-- 右侧：快速配置通道 -->
              <Col :xs="24" :lg="12">
                <Card class="quick-access-card" title="快速配置通道">
                  <div class="quick-access-grid">
                    <div class="quick-access-item" role="button" tabindex="0" @click="goToAuto('UiSceneList')" @keydown.enter="goToAuto('UiSceneList')">
                      <div class="quick-access-icon" style="background: #e8f3fd; color: #2080f0;">
                        <DesktopOutline style="width: 20px; height: 20px;"/>
                      </div>
                      <div class="quick-access-text">
                        <div class="quick-access-title">UI 场景管理</div>
                        <div class="quick-access-desc">免代码编排自动化</div>
                      </div>
                    </div>
                    <div class="quick-access-item" role="button" tabindex="0" @click="goToAuto('ApiList')" @keydown.enter="goToAuto('ApiList')">
                      <div class="quick-access-icon" style="background: #e8f7ef; color: #18a058;">
                        <CodeSlashOutline style="width: 20px; height: 20px;"/>
                      </div>
                      <div class="quick-access-text">
                        <div class="quick-access-title">接口用例管理</div>
                        <div class="quick-access-desc">API 用例设计与调试</div>
                      </div>
                    </div>
                    <div class="quick-access-item" role="button" tabindex="0" @click="goToAuto('PlanList')" @keydown.enter="goToAuto('PlanList')">
                      <div class="quick-access-icon" style="background: #fdf3e3; color: #f0a020;">
                        <CalendarOutline style="width: 20px; height: 20px;"/>
                      </div>
                      <div class="quick-access-text">
                        <div class="quick-access-title">自动化任务</div>
                        <div class="quick-access-desc">定时触发与计划管理</div>
                      </div>
                    </div>
                    <div class="quick-access-item" role="button" tabindex="0" @click="goToAuto('ReportList')" @keydown.enter="goToAuto('ReportList')">
                      <div class="quick-access-icon" style="background: #f5e8ff; color: #722ed1;">
                        <DocumentOutline style="width: 20px; height: 20px;"/>
                      </div>
                      <div class="quick-access-text">
                        <div class="quick-access-title">测试执行报告</div>
                        <div class="quick-access-desc">全局报告中心</div>
                      </div>
                    </div>
                  </div>
                </Card>
              </Col>
            </Row>
          </div>
        </TabPane>
      </Tabs>
    </Card>
  </div>

  <!-- 新建/编辑项目弹窗 -->
  <ProjectForm
    v-model:visible="projectFormVisible"
    :project="editingProject"
    :can-manage-owner="canManageProjectOwner"
    @success="handleProjectSuccess"
  />
  </div>
  </div>
</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'ProjectInfo' };
</script>

<script setup lang="ts">
import { computed, onActivated, onBeforeUnmount, onDeactivated, onMounted, ref, watch } from 'vue'
import {
  ArrowBackOutline,
  BugOutline,
  CalendarOutline,
  CheckmarkCircleOutline,
  CodeSlashOutline,
  DesktopOutline,
  DocumentOutline,
  ListOutline,
  StopOutline,
} from '@vicons/ionicons5';
import { Project } from "@/types/domain/Project";
import { getProjectById } from "@/api/MyApi/project";
import { getProjectOverview, getAutoOverview } from "@/api/MyApi/qa";
import { cancelTask } from "@/api/MyApi/task";
import {
  App,
  Button,
  Card,
  Col,
  Empty,
  Popconfirm,
  Progress,
  Row,
  Spin,
  TabPane,
  Tabs,
  Tag,
} from 'antdv-next';
import useLoadState from '@/hooks/useLoadState';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import LoadError from '@/components/load-error/index.vue';
import ProjectForm from "@/components/project-form/index.vue";
import RecorderGuideContent from "@/components/recorder-guide/RecorderGuideContent.vue";
import ProjectWelcome from "./components/ProjectWelcome.vue";
import { useProjectStore, useUserStore, usePermissionStore } from "@/store";
import useDataStore from "@/store/modules/nav";
import { TEAM_MEMBER_MANAGE } from "@/constants/permissions";
import router from "@/router";
import { useRoute } from 'vue-router';
import dayjs from 'dayjs';

const { message } = App.useApp();

// ========== 弹窗表单 ==========
const editingProject = ref<Project | null>(null);
const projectFormVisible = ref(false);

// ========== 当前项目数据 ==========
const currentProject = ref<Project>(new Project());
const projectStore = useProjectStore();
const userStore = useUserStore();
const permissionStore = usePermissionStore();

const canManageProjectOwner = computed(() => {
  const isSuperAdmin = userStore.role === 'super_admin';
  return isSuperAdmin || permissionStore.hasPermission(TEAM_MEMBER_MANAGE);
});

const displayUserName = computed(() => userStore.nickname || userStore.username || '');

// 返回入口统一回到团队工作台
const backTarget = { name: 'TeamWorkspace' };
const backLabel = '返回工作台';
const goBackToList = () => {
  router.replace(backTarget);
};

const loadProjectDetail = async (projectId: string | number) => {
  try {
    const { data } = await getProjectById(String(projectId));
    currentProject.value = data;
  } catch {
    currentProject.value = new Project();
  }
};

// ========== 处理从依赖项目页面被重定向回来的提示 ==========
const route = useRoute();
onMounted(() => {
  document.addEventListener('visibilitychange', handleVisibilityChange);
  if (route.query.noProject === '1' && !projectStore.hasProjectSelected) {
    message.warning('请先创建项目，再使用自动化测试功能');
    // 清理 query，避免刷新重复提示
    router.replace({
      name: 'ProjectInfo',
      query: {},
    });
  }
});

// ========== 状态映射 ==========
const statusMap: Record<string, { text: string; type: string }> = {
  ACTIVE: { text: '运行中', type: 'success' },
  normal: { text: '运行中', type: 'success' },
  COMPLETED: { text: '已完成', type: 'processing' },
  SUSPENDED: { text: '已搁置', type: 'warning' },
  disabled: { text: '已禁用', type: 'error' },
};
function statusText(status: string): string {
  return statusMap[status]?.text || status || '未知';
}
function statusTagType(status: string): string {
  return statusMap[status]?.type || 'default';
}

// ========== 日期格式化 ==========
function formatDate(date: any): string {
  if (!date) return '-';
  return dayjs(date).format('YYYY-MM-DD HH:mm');
}

// ========== 自动化指标卡片配置 ==========
const autoStatistics = computed(() => {
  const ui = Number(autoOverview.value.uiSceneCount) || 0;
  const apiScene = Number(autoOverview.value.apiSceneCount) || 0;
  const apiCase = Number(autoOverview.value.apiCaseCount) || 0;
  const plan = Number(autoOverview.value.planTotal) || 0;
  const today = Number(autoOverview.value.todayExecuteCount) || 0;
  const uiAvgPass = Number(autoOverview.value.uiAvgPassRate30d) || 0;

  return [
    {
      key: 'uiSceneCount',
      title: 'UI 测试场景',
      type: 'number',
      value: ui,
      icon: DesktopOutline,
      iconBg: '#e8f3fd',
      iconColor: '#2080f0',
      color: '#2080f0',
      route: { name: 'UiSceneList' },
    },
    {
      key: 'apiSceneCount',
      title: 'API 测试场景',
      type: 'number',
      value: apiScene,
      icon: CodeSlashOutline,
      iconBg: '#e8f7ef',
      iconColor: '#18a058',
      color: '#18a058',
      route: { name: 'ApiSceneList' },
    },
    {
      key: 'apiCaseCount',
      title: 'API 测试用例',
      type: 'number',
      value: apiCase,
      icon: DocumentOutline,
      iconBg: '#e5f9f9',
      iconColor: '#14c9c9',
      color: '#14c9c9',
      route: { name: 'ApiList' },
    },
    {
      key: 'planTotal',
      title: '自动化任务',
      type: 'number',
      value: plan,
      icon: CalendarOutline,
      iconBg: '#fdf3e3',
      iconColor: '#f0a020',
      color: '#f0a020',
      route: { name: 'PlanList' },
    },
    {
      key: 'todayExecuteCount',
      title: '今日执行次数',
      type: 'number',
      value: today,
      icon: CheckmarkCircleOutline,
      iconBg: '#f5e8ff',
      iconColor: '#722ed1',
      color: '#722ed1',
      route: { name: 'ReportList' },
    },
    {
      key: 'uiAvgPassRate30d',
      title: 'UI 平均通过率',
      type: 'percent',
      value: uiAvgPass,
      icon: CheckmarkCircleOutline,
      iconBg: '#e8f7ef',
      iconColor: '#18a058',
      color: '#18a058',
      route: { name: 'ReportList' },
    },
  ];
});

const handleMetricClick = (stat: any) => {
  if (stat.route) {
    router.push(stat.route);
  }
};

// 实时运行队列
const runningQueue = computed(() => autoOverview.value.runningQueue || []);

// 中断运行任务：对接 /api/task/stop/{planId}
const killRunningTask = async (item: any) => {
  if (!item.planId) {
    message.warning('未获取到任务信息，无法中断');
    return;
  }
  try {
    const res: any = await cancelTask(item.planId);
    if (res?.data || res?.code === 200) {
      message.success(`已中断「${item.reportName || item.planName}」`);
      loadAutoOverview(true);
    } else {
      message.warning('任务可能已结束，未执行中断');
    }
  } catch (e) {
    console.error(e);
    message.error('中断失败，请稍后重试');
  }
};

// 资产分布悬浮索引
const assetHoverIndex = ref(-1);

// ========== Tab 切换 ==========
const activeTab = ref('qa');

// ========== QA 概览数据 ==========
const qaOverview = ref<any>({});
const { loading: qaLoading, loadError: qaLoadError, track: trackQa } = useLoadState();

const loadQaOverview = async (silent = false) => {
  if (!projectStore.projectId) return;
  let res: any;
  if (silent) {
    try {
      res = await getProjectOverview(projectStore.projectId);
    } catch {
      return;
    }
  } else {
    res = await trackQa(getProjectOverview(projectStore.projectId));
  }
  if (!res) return;
  if (res.code !== 200) {
    if (!silent) qaLoadError.value = true;
    return;
  }
  if (res.data) qaOverview.value = res.data;
};

// ========== 自动化概览数据（首次切到自动化页签时加载） ==========
const autoOverview = ref<any>({});
const autoLoaded = ref(false);
const { loading: autoLoading, loadError: autoLoadError, track: trackAuto } = useLoadState();

const loadAutoOverview = async (silent = false) => {
  if (!projectStore.projectId) return;
  let res: any;
  if (silent) {
    try {
      res = await getAutoOverview(projectStore.projectId);
    } catch {
      return;
    }
  } else {
    res = await trackAuto(getAutoOverview(projectStore.projectId));
  }
  if (!res) return;
  if (res.code !== 200) {
    if (!silent) autoLoadError.value = true;
    return;
  }
  if (res.data) {
    autoOverview.value = res.data;
    autoLoaded.value = true;
  }
};

watch(activeTab, (tab) => {
  if (tab === 'auto' && projectStore.projectId && !autoLoaded.value && !autoLoading.value) {
    loadAutoOverview();
  }
});

// 运行队列存在时轮询进度；静默刷新，避免整页 loading 闪烁
const QUEUE_POLL_INTERVAL = 5000;
let queueTimer: ReturnType<typeof setInterval> | null = null;

const shouldPollQueue = () =>
  activeTab.value === 'auto' && autoLoaded.value && runningQueue.value.length > 0;

const stopQueuePolling = () => {
  if (queueTimer) {
    clearInterval(queueTimer);
    queueTimer = null;
  }
};

const startQueuePolling = () => {
  if (queueTimer || !shouldPollQueue() || document.hidden) return;
  queueTimer = setInterval(() => {
    if (!shouldPollQueue() || document.hidden) {
      stopQueuePolling();
      return;
    }
    loadAutoOverview(true);
  }, QUEUE_POLL_INTERVAL);
};

watch(
  () => shouldPollQueue(),
  (needPoll) => {
    if (needPoll) startQueuePolling();
    else stopQueuePolling();
  }
);

const handleVisibilityChange = () => {
  if (document.hidden) {
    stopQueuePolling();
  } else if (shouldPollQueue()) {
    startQueuePolling();
    loadAutoOverview(true);
  }
};

onDeactivated(stopQueuePolling);
onBeforeUnmount(() => {
  stopQueuePolling();
  document.removeEventListener('visibilitychange', handleVisibilityChange);
});

const refreshOverview = () => {
  if (!projectStore.projectId) return;
  const tasks: Promise<unknown>[] = [loadProjectDetail(projectStore.projectId), loadQaOverview(true)];
  if (autoLoaded.value) tasks.push(loadAutoOverview(true));
  return Promise.all(tasks);
};

// 首次进入由下方 projectId watch 初始化；从其他页签切回时静默刷新，避免展示旧数据
let activatedBefore = false;
onActivated(() => {
  if (!activatedBefore) {
    activatedBefore = true;
    return;
  }
  refreshOverview();
  startQueuePolling();
});

// 项目变化时并行加载项目详情与概览；自动化概览按需加载
watch(
  () => projectStore.projectId,
  async (newProjectId) => {
    autoLoaded.value = false;
    qaLoadError.value = false;
    autoLoadError.value = false;
    if (newProjectId) {
      await Promise.all([
        loadProjectDetail(newProjectId),
        loadQaOverview(),
        activeTab.value === 'auto' ? loadAutoOverview() : Promise.resolve(),
      ]);
    } else {
      currentProject.value = new Project();
      qaOverview.value = {};
      autoOverview.value = {};
    }
  },
  { immediate: true }
);

// ========== 自动化测试图表配置 ==========

// 7 天执行趋势 - 堆叠柱状图
const sevenDayTrendOption = computed(() => {
  const trend = autoOverview.value.sevenDayTrend || [];
  const dates = trend.map((d: any) => d.displayDate);
  const successData = trend.map((d: any) => d.success || 0);
  const failData = trend.map((d: any) => d.fail || 0);
  const hasData = successData.some((v: number) => v > 0) || failData.some((v: number) => v > 0);

  if (!hasData) {
    return {
      title: { text: '近 7 天暂无执行数据', left: 'center', top: 'center', textStyle: { color: '#86909c', fontSize: 14 } },
      xAxis: { type: 'category', data: dates, show: true },
      yAxis: { type: 'value', show: true },
      series: [],
    };
  }

  return {
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      backgroundColor: 'rgba(0,0,0,0.75)',
      borderColor: 'rgba(0,0,0,0.75)',
      textStyle: { color: '#fff' },
      formatter: (params: any[]) => {
        const dateItem = trend[params[0]?.dataIndex];
        const total = (dateItem?.success || 0) + (dateItem?.fail || 0);
        const success = dateItem?.success || 0;
        const fail = dateItem?.fail || 0;
        const successRate = total > 0 ? ((success / total) * 100).toFixed(1) : '0.0';
        const failRate = total > 0 ? ((fail / total) * 100).toFixed(1) : '0.0';
        return `<div style="font-weight:600;margin-bottom:4px;">${dateItem?.date || ''}</div>
                <div>总运行：${total} 次</div>
                <div>成功运行：${success} 次 (${successRate}%)</div>
                <div>失败运行：${fail} 次 (${failRate}%)</div>`;
      },
    },
    grid: { left: '2%', right: '4%', bottom: '4%', top: '12%', containLabel: true },
    legend: { top: 0, right: 0, data: ['成功', '失败'] },
    xAxis: {
      type: 'category',
      data: dates,
      axisLine: { lineStyle: { color: '#e5e6eb' } },
      axisLabel: { color: '#86909c' },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: '#f2f3f5' } },
      axisLabel: { color: '#86909c' },
    },
    series: [
      {
        name: '成功',
        type: 'bar',
        stack: 'total',
        barWidth: '45%',
        itemStyle: { color: '#18a058', borderRadius: [0, 0, 0, 0] },
        emphasis: { focus: 'series' },
        data: successData,
      },
      {
        name: '失败',
        type: 'bar',
        stack: 'total',
        barWidth: '45%',
        itemStyle: { color: '#d03050', borderRadius: [4, 4, 0, 0] },
        emphasis: { focus: 'series' },
        data: failData,
      },
    ],
  };
});

// 资产分布 - 环形图
const assetTotal = computed(() => {
  return (Number(autoOverview.value.uiSceneCount) || 0) + (Number(autoOverview.value.apiSceneCount) || 0);
});

const uiScenePercent = computed(() => {
  const total = assetTotal.value || 1;
  const ui = Number(autoOverview.value.uiSceneCount) || 0;
  return Math.round((ui / total) * 1000) / 10;
});

const apiScenePercent = computed(() => {
  const total = assetTotal.value || 1;
  const api = Number(autoOverview.value.apiSceneCount) || 0;
  return Math.round((api / total) * 1000) / 10;
});

const assetDonutOption = computed(() => {
  const ui = Number(autoOverview.value.uiSceneCount) || 0;
  const api = Number(autoOverview.value.apiSceneCount) || 0;
  const hasData = ui + api > 0;

  if (!hasData) {
    return {
      title: { text: '暂无自动化资产', left: 'center', top: 'center', textStyle: { color: '#86909c', fontSize: 14 } },
      series: [],
    };
  }

  return {
    tooltip: {
      trigger: 'item',
      formatter: '{b}: {c} ({d}%)',
    },
    color: ['#2080f0', '#18a058'],
    series: [
      {
        name: '资产分布',
        type: 'pie',
        radius: ['58%', '78%'],
        center: ['50%', '50%'],
        avoidLabelOverlap: false,
        itemStyle: { borderRadius: 8, borderColor: '#fff', borderWidth: 3 },
        label: { show: false },
        emphasis: {
          scale: true,
          scaleSize: 6,
          label: { show: true, formatter: '{b}\n{c}', fontSize: 14, fontWeight: 'bold' },
        },
        data: [
          { value: ui, name: 'UI 场景' },
          { value: api, name: 'API 场景' },
        ],
      },
    ],
  };
});

// 快捷跳转
const goToAuto = (name: string) => {
  router.push({ name });
};

// ========== QA 概览图表 ==========
const qaBugSeverityOption = computed(() => {
  const data = qaOverview.value.bugBySeverity || {};
  const entries = Object.entries(data).filter(([, v]: any) => v > 0);
  if (!entries.length) {
    return { title: { text: '暂无 BUG 数据', left: 'center', top: 'center', textStyle: { color: '#86909c', fontSize: 14 } } };
  }
  const severityMap: Record<string, string> = { FATAL: '致命', SERIOUS: '严重', NORMAL: '一般', TIPS: '提示' };
  const colorMap: Record<string, string> = { FATAL: '#d03050', SERIOUS: '#f0a020', NORMAL: '#2080f0', TIPS: '#86909c' };
  return {
    tooltip: { trigger: 'item', formatter: '{b}: {c} ({d}%)' },
    legend: { bottom: 0, left: 'center', itemWidth: 10, itemHeight: 10, textStyle: { fontSize: 12 } },
    color: entries.map(([k]: any) => colorMap[k] || '#86909c'),
    series: [{
      type: 'pie',
      radius: ['40%', '70%'],
      center: ['50%', '45%'],
      avoidLabelOverlap: false,
      itemStyle: { borderRadius: 6, borderColor: '#fff', borderWidth: 2 },
      label: { show: true, formatter: '{b}\n{c}', fontSize: 12 },
      data: entries.map(([k, v]: any) => ({ name: severityMap[k] || k, value: v })),
    }],
  };
});

const qaBugStatusOption = computed(() => {
  const data = qaOverview.value.bugByStatus || {};
  const entries = Object.entries(data).filter(([, v]: any) => v > 0);
  if (!entries.length) {
    return { title: { text: '暂无 BUG 数据', left: 'center', top: 'center', textStyle: { color: '#86909c', fontSize: 14 } } };
  }
  const statusMap: Record<string, string> = {
    NEW: '新建', CONFIRMED: '已确认', FIXING: '修复中', FIXED: '已修复',
    VERIFIED: '已验证', CLOSED: '已关闭', REJECTED: '已驳回'
  };
  const colorMap: Record<string, string> = {
    NEW: '#d03050', CONFIRMED: '#f0a020', FIXING: '#fcb040', FIXED: '#2080f0',
    VERIFIED: '#14c9c9', CLOSED: '#86909c', REJECTED: '#c9cdd4'
  };
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: '3%', right: '4%', bottom: '3%', top: '10%', containLabel: true },
    xAxis: { type: 'category', data: entries.map(([k]: any) => statusMap[k] || k), axisLabel: { fontSize: 11, rotate: 30 } },
    yAxis: { type: 'value', minInterval: 1 },
    series: [{
      type: 'bar',
      barWidth: '50%',
      data: entries.map(([k, v]: any) => ({ value: v, itemStyle: { color: colorMap[k] || '#86909c', borderRadius: [4, 4, 0, 0] } })),
      label: { show: true, position: 'top', fontSize: 12 },
    }],
  };
});

// 快捷跳转
const goToQa = (name: string) => {
  router.push({ name });
};

const severityLabel = (s: string) => {
  const map: Record<string, string> = { FATAL: '致命', SERIOUS: '严重', NORMAL: '一般', TIPS: '提示' };
  return map[s] || s;
};
const severityTagType = (s: string) => {
  const map: Record<string, string> = { FATAL: 'error', SERIOUS: 'warning', NORMAL: 'processing', TIPS: 'default' };
  return map[s] || 'default';
};
const bugStatusLabel = (s: string) => {
  const map: Record<string, string> = {
    NEW: '新建', CONFIRMED: '已确认', FIXING: '修复中', FIXED: '已修复',
    VERIFIED: '已验证', CLOSED: '已关闭', REJECTED: '已驳回'
  };
  return map[s] || s;
};
const bugStatusTagType = (s: string) => {
  const map: Record<string, string> = {
    NEW: 'error', CONFIRMED: 'warning', FIXING: 'warning', FIXED: 'processing',
    VERIFIED: 'processing', CLOSED: 'default', REJECTED: 'default'
  };
  return map[s] || 'default';
};
const reqStatusLabel = (s: string) => {
  const map: Record<string, string> = {
    DRAFT: '草稿', REVIEWING: '评审中', CONFIRMED: '已确认', DEVELOPING: '开发中',
    TESTING: '测试中', RELEASED: '已上线', CLOSED: '已关闭'
  };
  return map[s] || s;
};
const reqStatusTagType = (s: string) => {
  const map: Record<string, string> = {
    DRAFT: 'default', REVIEWING: 'processing', CONFIRMED: 'processing', DEVELOPING: 'warning',
    TESTING: 'default', RELEASED: 'success', CLOSED: 'default'
  };
  return map[s] || 'default';
};
const reqPriorityTagType = (p: string) => {
  const map: Record<string, string> = { P0: 'error', P1: 'warning', P2: 'processing', P3: 'default' };
  return map[p] || 'default';
};
const planStatusLabel = (s: string) => {
  const map: Record<string, string> = { DRAFT: '草稿', READY: '就绪', RUNNING: '执行中', COMPLETED: '已完成' };
  return map[s] || s;
};
const planStatusTagType = (s: string) => {
  const map: Record<string, string> = { DRAFT: 'default', READY: 'processing', RUNNING: 'warning', COMPLETED: 'success' };
  return map[s] || 'default';
};

// ========== 新建/编辑项目 ==========
const handleCreateOrUpdateProject = (project: Project | null) => {
  editingProject.value = project;
  projectFormVisible.value = true;
};

const handleProjectSuccess = async (project?: Project) => {
  const dataStore = useDataStore();
  await dataStore.fetchData();

  if (project?.id) {
    // 编辑成功：刷新当前展示的项目详情
    if (project.id === projectStore.projectId) {
      await loadProjectDetail(project.id);
    }
  } else {
    // 新建成功：自动切换到最新的项目（列表通常按创建时间倒序）
    if (dataStore.data && dataStore.data.length > 0) {
      const latestProject = dataStore.data[0] as Project;
      if (latestProject.id) {
        projectStore.setProject(latestProject.id, latestProject.projectName);
        await loadProjectDetail(latestProject.id);
      }
    }
  }
};
</script>

<style scoped>
/* 项目概览 */
.project-overview {
  height: 100%;
  padding: 0 20px 20px;
  display: flex;
  flex-direction: column;
}
.project-title-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.recorder-guide-inline-card {
  flex-shrink: 0;
  margin-bottom: 16px;
  border-radius: 12px;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.03);
}
.recorder-guide-inline-card :deep(.ant-card-body) {
  padding: 12px 20px;
}

.project-content {
  border-radius: 12px;
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.project-content :deep(.ant-card-head) {
  flex-shrink: 0;
}
.project-content :deep(.ant-card-body) {
  padding: 8px 16px 16px;
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

/* Tabs：逐层 flex 撑满卡片，内容区内部滚动 */
.project-tabs {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.project-tabs :deep(.ant-tabs-body-holder) {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  padding-top: 8px;
}
.project-tabs :deep(.ant-tabs-body) {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.project-tabs :deep(.ant-tabs-content:not(.ant-tabs-content-hidden)) {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.project-tabs :deep(.ant-card-head) {
  min-height: 40px;
  padding: 0 12px;
}
.project-tabs :deep(.ant-card-head-title) {
  padding: 8px 0;
  font-size: 14px;
}
.qa-tab-body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  display: flex;
  flex-direction: column;
}

/* 图表卡片 */
.chart-card {
  border-radius: 12px;
}
.chart-card :deep(.ant-card-body) {
  padding: 4px 12px 12px;
}

/* QA 统计卡片 */
.qa-stat-card {
  text-align: center;
  cursor: pointer;
  transition: all 0.3s ease;
  border-radius: 10px;
}
.qa-stat-card :deep(.ant-card-body) {
  padding: 10px 8px;
}
.qa-stat-card:hover {
  transform: translateY(-3px);
  box-shadow: 0 8px 20px -4px rgba(0,0,0,0.1);
}

/* 键盘可达卡片的焦点态 */
.qa-stat-card:focus-visible,
.qa-recent-item:focus-visible,
.qa-plan-item:focus-visible,
.auto-metric-card:focus-visible,
.quick-access-item:focus-visible {
  outline: 2px solid var(--ant-color-primary);
  outline-offset: -2px;
}
.qa-stat-icon {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
  margin-bottom: 4px;
}
.qa-stat-num {
  font-size: 18px;
  font-weight: 700;
  color: var(--ant-color-text);
  line-height: 1.2;
}
.qa-stat-label {
  font-size: 12px;
  color: var(--ant-color-text-tertiary);
  margin-top: 2px;
}

/* 最近动态 */
.qa-recent-card :deep(.ant-card-body) {
  padding: 4px 12px 12px;
}
.qa-recent-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.qa-recent-item {
  padding: 8px 10px;
  background: var(--ant-color-fill-quaternary);
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.2s;
}
.qa-recent-item:hover {
  background: var(--ant-color-fill-tertiary);
}
.qa-recent-line {
  display: flex;
  align-items: center;
  gap: 4px;
  margin-bottom: 2px;
}
.qa-recent-code {
  font-size: 12px;
  color: var(--ant-color-primary);
  font-weight: 600;
  margin-left: 4px;
}
.qa-recent-title {
  font-size: 13px;
  color: var(--ant-color-text);
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.qa-recent-meta {
  font-size: 12px;
  color: var(--ant-color-text-tertiary);
  margin-top: 2px;
}

/* 最近测试计划 */
.qa-plan-card :deep(.ant-card-body) {
  padding: 4px 12px 12px;
}
.qa-plan-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.qa-plan-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 12px;
  background: var(--ant-color-fill-quaternary);
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.2s;
  gap: 12px;
}
.qa-plan-item:hover {
  background: var(--ant-color-fill-tertiary);
}
.qa-plan-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--ant-color-text);
}
.qa-plan-meta {
  margin-top: 2px;
  font-size: 12px;
}
.qa-plan-progress {
  flex-shrink: 0;
  width: 180px;
}
.qa-plan-bar-bg {
  position: relative;
  height: 6px;
  background: var(--ant-color-border-secondary);
  border-radius: 3px;
  overflow: hidden;
  display: flex;
}
.qa-plan-bar-pass {
  height: 100%;
  background: #18a058;
  border-radius: 3px 0 0 3px;
}
.qa-plan-bar-fail {
  height: 100%;
  background: #d03050;
}
.qa-plan-legend {
  display: flex;
  gap: 8px;
  margin-top: 4px;
  font-size: 11px;
  color: var(--ant-color-text-tertiary);
  justify-content: center;
}
.qa-plan-legend .dot {
  display: inline-block;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  margin-right: 2px;
}
.qa-plan-legend .dot.pass { background: #18a058; }
.qa-plan-legend .dot.fail { background: #d03050; }
.qa-plan-legend .dot.block { background: #f0a020; }
.qa-plan-legend .dot.unexec { background: #c9cdd4; }

@media (max-width: 768px) {
  .qa-plan-item {
    flex-direction: column;
    align-items: flex-start;
  }
  .qa-plan-progress {
    width: 100%;
  }
}

/* ==================== 自动化测试 Tab 新布局 ==================== */

.auto-tab-body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

/* 6 列指标卡片 */
.auto-metrics-grid {
  width: 100%;
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 12px;
}
@media (max-width: 1919px) {
  .auto-metrics-grid { grid-template-columns: repeat(5, minmax(0, 1fr)); }
}
@media (max-width: 1535px) {
  .auto-metrics-grid { grid-template-columns: repeat(4, minmax(0, 1fr)); }
}
@media (max-width: 1279px) {
  .auto-metrics-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); }
}
@media (max-width: 1023px) {
  .auto-metrics-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 639px) {
  .auto-metrics-grid { grid-template-columns: 1fr; }
}
.auto-metric-card {
  cursor: pointer;
  border-radius: 12px;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}
.auto-metric-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 8px 22px -6px rgba(0, 0, 0, 0.12);
}
.auto-metric-card :deep(.ant-card-body) {
  padding: 10px 12px;
}
.metric-card-inner {
  display: flex;
  align-items: center;
  gap: 10px;
}
.metric-icon {
  width: 36px;
  height: 36px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.metric-content {
  flex: 1;
  min-width: 0;
}
.metric-title {
  font-size: 12px;
  color: var(--ant-color-text-secondary);
  margin-bottom: 2px;
}
.metric-value {
  font-size: 22px;
  font-weight: 700;
  line-height: 1.1;
}
.metric-number {
  font-size: 22px;
}
.metric-unit {
  font-size: 13px;
  font-weight: 500;
  margin-left: 2px;
}

/* 中间黄金双面板 */
.auto-middle-grid {
  width: 100%;
  display: grid;
  flex: 1 1 auto;
  grid-template-columns: 7fr 3fr;
  gap: 12px;
  min-height: 280px;
}
@media (min-width: 1280px) {
  .auto-middle-grid { grid-template-rows: minmax(0, 1fr); }
}
@media (max-width: 1279px) {
  .auto-middle-grid { grid-template-columns: 1fr; }
}
.trend-card {
  display: flex;
  flex-direction: column;
  min-height: 0;
}
.trend-card :deep(.ant-card-body) {
  padding: 4px 12px 12px;
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.trend-chart {
  position: relative;
  flex: 1;
  min-height: 200px;
}
.trend-chart :deep(.chart-container) {
  position: absolute;
  inset: 0;
  width: 100% !important;
  height: 100% !important;
}

/* 实时运行队列 */
.queue-card {
  display: flex;
  flex-direction: column;
  min-height: 0;
}
.queue-card :deep(.ant-card-body) {
  padding: 4px 12px 12px;
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.queue-body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}
.queue-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.queue-item {
  position: relative;
  padding: 10px 12px;
  background: var(--ant-color-fill-quaternary);
  border-radius: 8px;
  transition: background 0.2s ease;
  overflow: hidden;
}
.queue-item:hover {
  background: var(--ant-color-fill-tertiary);
}
.queue-item:hover .queue-kill-btn,
.queue-item:focus-within .queue-kill-btn,
.queue-kill-btn:focus-visible {
  opacity: 1;
  transform: translateX(0);
}
.queue-item-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 4px;
}
.queue-item-title {
  flex: 1;
  font-size: 13px;
  font-weight: 600;
  color: var(--ant-color-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.queue-item-plan {
  font-size: 12px;
  color: var(--ant-color-text-tertiary);
  margin-bottom: 6px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.queue-progress-wrap {
  display: flex;
  align-items: center;
  gap: 10px;
}
.queue-progress {
  flex: 1;
}
.queue-progress-text {
  font-size: 12px;
  color: #18a058;
  font-weight: 600;
  white-space: nowrap;
}
.queue-actions {
  position: absolute;
  top: 10px;
  right: 12px;
}
.queue-kill-btn {
  opacity: 0;
  transform: translateX(10px);
  transition: all 0.2s ease;
}

/* 呼吸灯 */
.breathing {
  animation: breathing 1.6s ease-in-out infinite;
}
@keyframes breathing {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.55; }
}

/* 底部面板 */
.auto-bottom-grid {
  width: 100%;
  flex-shrink: 0;
}
.auto-bottom-grid :deep(.ant-col) {
  display: flex;
}
.auto-bottom-grid :deep(.ant-col > .ant-card) {
  flex: 1;
}
.asset-card :deep(.ant-card-body) {
  padding: 4px 12px 12px;
}
.asset-card-body {
  display: flex;
  align-items: center;
  gap: 16px;
}
.asset-donut {
  position: relative;
  width: 160px;
  height: 200px;
  flex-shrink: 0;
}
.asset-donut-center {
  position: absolute;
  top: 50%;
  left: 50%;
  transform: translate(-50%, -50%);
  text-align: center;
  pointer-events: none;
}
.asset-donut-total {
  font-size: 24px;
  font-weight: 700;
  color: var(--ant-color-text);
  line-height: 1.1;
}
.asset-donut-label {
  font-size: 12px;
  color: var(--ant-color-text-tertiary);
  margin-top: 2px;
}
.asset-legend {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
}
.asset-legend-item {
  cursor: pointer;
  transition: opacity 0.2s ease;
}
.asset-legend-item:hover,
.asset-legend-item.active {
  opacity: 1;
}
.asset-legend-item:not(:hover):not(.active) {
  opacity: 0.75;
}
.asset-legend-bar {
  height: 6px;
  background: var(--ant-color-border-secondary);
  border-radius: 3px;
  overflow: hidden;
  margin-bottom: 6px;
}
.asset-legend-fill {
  width: 100%;
  height: 100%;
  border-radius: 4px;
  transform-origin: left center;
  transition: transform 0.4s ease;
}
.asset-legend-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
}
.asset-legend-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}
.asset-legend-name {
  flex: 1;
  color: var(--ant-color-text);
  font-weight: 500;
}
.asset-legend-count {
  color: var(--ant-color-text);
  font-weight: 600;
}
.asset-legend-percent {
  color: var(--ant-color-text-tertiary);
  font-size: 12px;
}

/* 快速配置通道 */
.quick-access-card :deep(.ant-card-body) {
  padding: 12px;
}
.quick-access-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.quick-access-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 10px;
  cursor: pointer;
  transition: transform 0.2s ease, border-color 0.2s ease, box-shadow 0.2s ease;
}
.quick-access-item:hover {
  transform: scale(1.01);
  border-color: var(--ant-color-primary);
  box-shadow: 0 4px 14px -4px rgba(47, 107, 255, 0.15);
}
.quick-access-icon {
  width: 36px;
  height: 36px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.quick-access-text {
  flex: 1;
  min-width: 0;
}
.quick-access-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ant-color-text);
  margin-bottom: 2px;
}
.quick-access-desc {
  font-size: 12px;
  color: var(--ant-color-text-tertiary);
}

/* 响应式适配 */
@media (max-width: 1200px) {
  .auto-tab-body {
    gap: 10px;
  }
}

@media (max-width: 962px) {
  .asset-card-body {
    flex-direction: column;
    align-items: center;
  }
  .asset-legend {
    width: 100%;
  }
}

@media (max-width: 576px) {
  .metric-card-inner {
    gap: 8px;
  }
  .metric-icon {
    width: 32px;
    height: 32px;
  }
  .metric-number {
    font-size: 18px;
  }
  .quick-access-grid {
    grid-template-columns: 1fr;
  }
}
</style>
