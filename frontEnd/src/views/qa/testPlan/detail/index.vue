<template>
  <div class="test-plan-detail-page" v-if="projectStore.hasProjectSelected">
    <Breadcrumb :items="['menu.qa', 'menu.qa.testPlan', planData.planName || $t('qa.testPlan.detail')]"/>

    <!-- 计划基本信息 -->
    <Card class="plan-info-card" size="small">
      <div class="plan-header-row">
        <span class="plan-title">{{ planData.planName || '-' }}</span>
        <Space>
          <Button @click="showEditModal">
            <template #icon><icon-edit /></template>
            {{ $t('qa.testPlan.action.edit') }}
          </Button>
          <Button @click="handleCopyPlan">
            <template #icon><icon-copy /></template>
            {{ $t('qa.testPlan.action.copy') }}
          </Button>
          <Popconfirm :title="$t('qa.testPlan.deleteConfirm')" @confirm="handleDeletePlan">
            <Button danger>
              <template #icon><icon-delete /></template>
              {{ $t('qa.common.delete') }}
            </Button>
          </Popconfirm>
          <Button @click="handleGenerateReport">
            <template #icon><icon-file /></template>
            {{ $t('qa.testPlan.generateReport') }}
          </Button>
        </Space>
      </div>
      <div class="plan-progress-row">
        <span class="plan-progress-text">{{ $t('qa.testPlan.execProgress', { done: resultStats.total - resultStats.unexec, total: resultStats.total, rate: resultStats.total > 0 ? Math.round(resultStats.pass / resultStats.total * 100) : 0 }) }}</span>
      </div>
      <!-- 执行结果占比条：成功绿/失败红/阻塞橙/未执行灰 -->
      <div class="plan-progress-bar-bg">
        <Tooltip v-if="resultStats.pass" :title="`${$t('qa.testPlan.result.success')} ${resultStats.pass}`">
          <div class="seg seg-pass" :style="{ width: (resultStats.pass / resultStats.total * 100) + '%' }"></div>
        </Tooltip>
        <Tooltip v-if="resultStats.fail" :title="`${$t('qa.testPlan.result.fail')} ${resultStats.fail}`">
          <div class="seg seg-fail" :style="{ width: (resultStats.fail / resultStats.total * 100) + '%' }"></div>
        </Tooltip>
        <Tooltip v-if="resultStats.block" :title="`${$t('qa.testPlan.result.block')} ${resultStats.block}`">
          <div class="seg seg-block" :style="{ width: (resultStats.block / resultStats.total * 100) + '%' }"></div>
        </Tooltip>
        <Tooltip v-if="resultStats.unexec" :title="`${$t('qa.testPlan.result.unexecuted')} ${resultStats.unexec}`">
          <div class="seg seg-unexec" :style="{ width: (resultStats.unexec / resultStats.total * 100) + '%' }"></div>
        </Tooltip>
      </div>
    </Card>

    <!-- 用例执行列表 -->
    <Tabs :active-key="activeTab" type="line" size="small" class="plan-main-tabs" @change="handleTabChange">
        <!-- Tab: 测试规划（脑图） -->
        <TabPane key="mindmap" :tab="$t('qa.testPlan.tab.mindmap')">
          <Card class="list-card" variant="borderless">
          <MindMapExec
              v-if="activeTab === 'mindmap'"
              ref="mindMapRef"
              :plan-id="planId"
              :case-list="caseList"
              :plan-name="planData.planName || ''"
              @open-drawer="handleOpenCaseDrawer"
          />
          </Card>
        </TabPane>

        <!-- Tab: 功能用例 -->
        <TabPane key="cases">
          <template #tab>
            {{ $t('qa.testPlan.tab.cases') }}
            <span class="tab-count-badge">{{ caseList.length }}</span>
          </template>
          <div class="case-view-wrap">
            <!-- 列表/脑图 视图切换 -->
            <div class="case-view-toggle">
              <RadioGroup v-model:value="caseViewMode" size="small">
                <RadioButton value="list"><icon-list /> {{ $t('qa.testPlan.view.list') }}</RadioButton>
                <RadioButton value="mindmap"><icon-mind-mapping /> {{ $t('qa.testPlan.view.mindmap') }}</RadioButton>
              </RadioGroup>
            </div>
          <div class="main-row">
            <!-- 左栏：树筛选（列表/脑图两种视图共用） -->
            <div class="col side-col" :style="sideColStyle">
              <Card class="tree-card" size="small" variant="borderless">
                <div class="case-tree-panel">
              <RadioGroup v-model:value="treeMode" @change="onTreeModeChange" class="tree-mode-switch">
                <RadioButton value="testpoint">{{ $t('qa.testPlan.tree.testpoint') }}</RadioButton>
                <RadioButton value="module">{{ $t('qa.testPlan.module') }}</RadioButton>
              </RadioGroup>
              <InputSearch v-model:value="treeKeyword" :placeholder="$t('qa.testPlan.tree.searchPlaceholder')" allow-clear size="small" class="tree-search" />
              <div class="case-tree-scroll">
                <Tree
                  v-model:expandedKeys="treeExpandedKeys"
                  :tree-data="filteredTreeData"
                  :field-names="treeFieldNames"
                  :selected-keys="selectedTreeKeys"
                  :block-node="true"
                  @select="onTreeSelect"
                >
                  <template #titleRender="node">
                    <span class="tree-node-title-row">
                      <template v-if="treeMode === 'testpoint'">
                        <icon-apps v-if="node.key === 0" style="font-size: 12px; color: var(--color-text-3); margin-right: 4px; flex-shrink: 0" />
                        <icon-bookmark v-else style="font-size: 12px; color: var(--color-text-3); margin-right: 4px; flex-shrink: 0" />
                      </template>
                      <template v-else>
                        <icon-apps v-if="node.id === 0" style="font-size: 12px; color: var(--color-text-3); margin-right: 4px; flex-shrink: 0" />
                        <icon-folder v-else style="font-size: 12px; color: var(--color-text-3); margin-right: 4px; flex-shrink: 0" />
                      </template>
                      <span class="tree-node-label" :title="treeMode === 'testpoint' ? node.label : node.moduleName">
                        {{ treeMode === 'testpoint' ? node.label : node.moduleName }}
                      </span>
                      <span class="tree-node-count">{{ treeMode === 'testpoint' ? (node.count ?? 0) : (node.caseCount ?? 0) }}</span>
                    </span>
                  </template>
                </Tree>
              </div>
                </div>
              </Card>
            </div>
            <div
                class="main-resizer"
                :class="{ 'is-collapsed': isSidebarCollapsed }"
                @mousedown="startResizeSidebar"
            >
              <div v-if="isSidebarCollapsed" class="sidebar-expand-btn">
                <icon-right class="sidebar-expand-icon" />
              </div>
              <span v-else class="resizer-line" />
            </div>
            <!-- 右侧：用例列表 / 脑图 -->
            <div class="col content-col">
              <Card class="list-card" variant="borderless" v-show="caseViewMode === 'list'">
                <div class="case-list-panel">
      <!-- 用例筛选工具栏 -->
      <div class="case-filter-toolbar">
        <Space>
          <Input
              v-model:value="caseFilterKeyword"
              :placeholder="$t('qa.testPlan.caseSearchPlaceholder')"
              allow-clear
              style="width: 200px;"
              @change="selectedCaseKeys = []"
          />
          <Select
              v-model:value="caseFilterResult"
              :placeholder="$t('qa.testPlan.execResult')"
              :options="caseResultOptions"
              allow-clear
              style="width: 130px;"
              @change="selectedCaseKeys = []"
          />
          <Select
              v-model:value="caseFilterPriority"
              :placeholder="$t('qa.testCase.priority')"
              :options="casePriorityOptions"
              allow-clear
              style="width: 110px;"
              @change="selectedCaseKeys = []"
          />
          <Button @click="handleResetCaseFilter">
            <template #icon><icon-refresh /></template>
            {{ $t('qa.common.reset') }}
          </Button>
        </Space>
      </div>

      <!-- 批量操作工具栏 -->
      <div v-if="selectedCaseKeys.length > 0" class="batch-toolbar">
        <span class="batch-count">{{ $t('qa.testPlan.selectedCount', { count: selectedCaseKeys.length }) }}</span>
        <Divider type="vertical" />
        <Space>
          <Button type="text" size="small" @click="handleBatchExecute('PASS')">
            <template #icon><icon-check style="color: rgb(var(--success-6));" /></template>
            {{ $t('qa.testPlan.batchPass') }}
          </Button>
          <Button type="text" size="small" danger @click="handleBatchExecute('FAIL')">
            <template #icon><icon-close /></template>
            {{ $t('qa.testPlan.batchFail') }}
          </Button>
          <Button type="text" size="small" @click="handleBatchExecute('BLOCK')">
            <template #icon><icon-exclamation-circle style="color: rgb(var(--warning-6));" /></template>
            {{ $t('qa.testPlan.batchBlock') }}
          </Button>
          <Popconfirm :title="$t('qa.testPlan.batchRemoveConfirm', { count: selectedCaseKeys.length })" @confirm="handleBatchRemove">
            <Button type="text" size="small" danger>
              <template #icon><icon-delete /></template>
              {{ $t('qa.testPlan.batchRemove') }}
            </Button>
          </Popconfirm>
          <Divider type="vertical" />
          <Button type="text" size="small" @click="handleClearSelection">{{ $t('qa.testPlan.clearSelection') }}</Button>
        </Space>
      </div>

      <Table
          :data-source="filteredCaseList"
          :columns="columns"
          :loading="loading"
          row-key="id"
          :scroll="{ x: 'max-content', y: tableScrollY }"
          :row-selection="caseRowSelection"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'caseName'">
            <Tooltip :title="record.caseName">
              <TypographyLink @click="handlePreviewCase(record)">{{ record.caseName }}</TypographyLink>
            </Tooltip>
          </template>
          <template v-else-if="column.key === 'priority'">
            <Tag :color="priorityColor(record.priority)" size="small">
              <icon-flag style="margin-right: 4px" />
              {{ record.priority }}
            </Tag>
          </template>
          <template v-else-if="column.key === 'executeResult'">
            <!-- 行内编辑执行结果，选择即保存 -->
            <Select
              :value="record.executeResult || 'UNEXECUTED'"
              size="small"
              :options="executeResultOptions"
              @change="(val: any) => handleInlineExecute(record, val)"
            />
          </template>
          <template v-else-if="column.key === 'bugCount'">
            <Tag
              v-if="record.bugList && record.bugList.length"
              color="red"
              size="small"
              style="cursor: pointer;"
              @click="handleOpenBugListDrawer(record)"
            >
              {{ record.bugList.length }}
            </Tag>
            <span v-else style="color: #86909c;">0</span>
          </template>
          <template v-else-if="column.key === 'actions'">
            <Space class="op-icons" :size="0">
              <Button
                v-for="op in visibleOps(record)"
                :key="op.key"
                type="text"
                size="small"
                :danger="op.danger"
                :disabled="op.disabled"
                @click="op.handler(record)"
              >
                {{ op.label }}
              </Button>
              <Dropdown v-if="overflowOps(record).length" trigger="click" :menu="overflowMenu(record)">
                <Button type="text" size="small">
                  ...
                </Button>
              </Dropdown>
            </Space>
          </template>
        </template>
      </Table>
                </div>
              </Card>
              <!-- 脑图视图（跟随左栏树选中联动过滤，模块模式根节点显示选中模块名） -->
              <CaseMindMap v-if="caseViewMode === 'mindmap'" :plan-id="planId" :filter-case-ids="mindmapFilterIds" :root-label="mindmapRootLabel" :flat-cases="mindmapFlat" :group-by-module="mindmapGroupByModule" :module-list="flatModuleList" :case-module-map="planCaseModuleMap" class="case-mindmap-fill" @refresh="loadPlanDetail" />
            </div>
          </div>
          </div>
        </TabPane>

        <!-- Tab: 缺陷列表 -->
        <TabPane key="bugs">
          <template #tab>
            {{ $t('qa.testPlan.tab.bugs') }}
            <span class="tab-count-badge">{{ planBugList.length }}</span>
          </template>
          <Card class="list-card" variant="borderless">
          <Table :data-source="planBugList" :columns="bugListColumns" row-key="id" :scroll="{ x: 'max-content', y: tableScrollY }">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'bugTitle'">
                <Tooltip :title="record.title">
                  <TypographyLink @click="handleOpenBugDetail(record)">{{ record.title }}</TypographyLink>
                </Tooltip>
              </template>
              <template v-else-if="column.key === 'status'">
                <Tag :color="bugStatusColor(record.status)" size="small">{{ bugStatusText(record.status) }}</Tag>
              </template>
              <template v-else-if="column.key === 'caseCount'">{{ record.caseCount ?? 0 }}</template>
              <template v-else-if="column.key === 'assigneeName'">{{ record.assigneeName || '-' }}</template>
              <template v-else-if="column.key === 'createTime'">{{ record.createTime || '-' }}</template>
            </template>
          </Table>
          <Empty v-if="planBugList.length === 0" :description="$t('qa.testPlan.noPlanBugs')" style="padding: 40px 0;" />
          </Card>
        </TabPane>

        <!-- Tab: 执行历史 -->
        <TabPane key="history" :tab="$t('qa.testPlan.tab.history')">
          <Card class="list-card" variant="borderless">
          <Table :data-source="planHistoryList" :columns="historyColumns" row-key="id" :scroll="{ x: 'max-content', y: tableScrollY }">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'historyResult'">
                <Tag :color="resultColor(record.executeResult)" size="small">
                  <component :is="resultIcon(record.executeResult)" style="margin-right: 4px" />
                  {{ resultText(record.executeResult) }}
                </Tag>
              </template>
            </template>
          </Table>
          <Empty v-if="planHistoryList.length === 0" :description="$t('qa.testPlan.noHistory')" style="padding: 40px 0;" />
          </Card>
        </TabPane>
      </Tabs>

    <!-- 编辑计划弹窗 -->
    <Modal
        v-model:open="editModalVisible"
        :title="$t('qa.testPlan.modal.edit')"
        :width="560"
        @ok="handleSaveEdit"
        @cancel="editModalVisible = false"
        :mask-closable="false"
    >
      <Form :model="editForm" layout="vertical">
        <FormItem :label="$t('qa.testPlan.name')" required>
          <Input v-model:value="editForm.planName" :placeholder="$t('qa.testPlan.namePlaceholder')"/>
        </FormItem>
        <FormItem :label="$t('qa.testPlan.module')">
          <TreeSelect
              v-model:value="editForm.moduleId"
              :tree-data="planModuleTreeData"
              :field-names="{ label: 'moduleName', value: 'id', children: 'children' }"
              allow-clear
              :placeholder="$t('qa.testPlan.modulePlaceholder')"
              style="width: 100%"
          />
        </FormItem>
        <FormItem :label="$t('qa.testPlan.description')">
          <TextArea v-model:value="editForm.description" :auto-size="{ minRows: 3 }" :placeholder="$t('qa.testPlan.descPlaceholder')"/>
        </FormItem>
        <FormItem :label="$t('qa.testPlan.tags')">
          <Select v-model:value="editForm.tags" mode="tags" :options="[]" :placeholder="$t('qa.testPlan.tagsPlaceholder')" allow-clear style="width: 100%"/>
        </FormItem>
        <FormItem :label="$t('qa.testPlan.status')">
          <Select v-model:value="editForm.status" :options="planStatusEditOptions"/>
        </FormItem>
        <Row :gutter="16">
          <Col :span="12">
            <FormItem :label="$t('qa.testPlan.startTime')">
              <DatePicker v-model:value="editForm.startTime" show-time value-format="YYYY-MM-DD HH:mm:ss" style="width: 100%;"/>
            </FormItem>
          </Col>
          <Col :span="12">
            <FormItem :label="$t('qa.testPlan.endTime')">
              <DatePicker v-model:value="editForm.endTime" show-time value-format="YYYY-MM-DD HH:mm:ss" style="width: 100%;"/>
            </FormItem>
          </Col>
        </Row>
      </Form>
    </Modal>

    <!-- 用例预览抽屉 -->
    <Drawer
        :open="previewVisible"
        :title="previewData.caseName"
        :size="600"
        @close="previewVisible = false"
    >
      <Descriptions :column="2" layout="vertical" :label-style="{ fontWeight: 'bold' }">
        <DescriptionsItem :label="$t('qa.testCase.code')">{{ previewData.caseCode }}</DescriptionsItem>
        <DescriptionsItem :label="$t('qa.testCase.type')">{{ caseTypeText(previewData.caseType) }}</DescriptionsItem>
        <DescriptionsItem :label="$t('qa.testCase.priority')">{{ previewData.priority }}</DescriptionsItem>
        <DescriptionsItem :label="$t('qa.testPlan.execResult')">{{ resultText(previewData.executeResult) }}</DescriptionsItem>
      </Descriptions>
      <Divider/>
      <h4 style="margin-bottom: 8px;">{{ $t('qa.testCase.preCondition') }}</h4>
      <div class="rich-text-preview" v-html="renderHtml(previewData.preCondition, $t('qa.testPlan.none'))"/>
      <Divider/>
      <h4 style="margin-bottom: 8px;">{{ $t('qa.testCase.steps') }}</h4>
      <div v-if="previewSteps.length">
        <div v-for="(step, index) in previewSteps" :key="index" style="margin-bottom: 12px;">
          <div style="font-weight: bold; color: #86909c; margin-bottom: 4px;">{{ $t('qa.testCase.step') }} {{ index + 1 }}</div>
          <div class="rich-text-preview" v-html="renderHtml(step.step, '-')"/>
          <div style="color: #86909c; margin-top: 4px;">{{ $t('qa.testCase.expected') }}：</div>
          <div class="rich-text-preview" v-html="renderHtml(step.expected, '-')"/>
        </div>
      </div>
      <div v-else style="color: #86909c;">{{ $t('qa.testPlan.noSteps') }}</div>
    </Drawer>

    <!-- BUG详情抽屉（复用BUG池同款，支持编辑/评论/操作日志） -->
    <BugDetailDrawer
        v-model:visible="bugDetailVisible"
        :bug-id="currentBugId"
        @refresh="loadPlanDetail"
    />

    <!-- BUG预览抽屉 -->
    <Drawer
        :open="bugPreviewVisible"
        :title="$t('qa.testPlan.bugDetail')"
        :size="560"
        @close="bugPreviewVisible = false"
    >
      <div class="bug-preview-body">
        <!-- 标题区 -->
        <div class="bug-preview-title">{{ bugPreviewData.title }}</div>
        <div class="bug-preview-tags">
          <Tag :color="bugStatusColor(bugPreviewData.status)">{{ bugStatusText(bugPreviewData.status) }}</Tag>
          <Tag :color="severityColor(bugPreviewData.severity)">{{ severityText(bugPreviewData.severity) }}</Tag>
          <Tag :color="priorityColor(bugPreviewData.priority)">{{ bugPreviewData.priority }}</Tag>
        </div>

        <!-- 元信息区 -->
        <div class="bug-preview-meta">
          <div class="meta-item">
            <span class="meta-label">{{ $t('qa.testPlan.exec.bugCode') }}</span>
            <span class="meta-value">{{ bugPreviewData.bugCode || '-' }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">{{ $t('qa.testPlan.bug.environment') }}</span>
            <span class="meta-value">{{ environmentText(bugPreviewData.environment) }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">{{ $t('qa.testPlan.bug.foundVersion') }}</span>
            <span class="meta-value">{{ bugPreviewData.foundVersion || '-' }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">{{ $t('qa.testPlan.bug.fixedVersion') }}</span>
            <span class="meta-value">{{ bugPreviewData.fixedVersion || '-' }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">{{ $t('qa.testPlan.bug.deadline') }}</span>
            <span class="meta-value">{{ bugPreviewData.deadline || '-' }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">{{ $t('qa.testPlan.bug.reproduceRate') }}</span>
            <span class="meta-value">{{ reproduceRateText(bugPreviewData.reproduceRate) }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">{{ $t('qa.bug.reporter') }}</span>
            <span class="meta-value">{{ bugPreviewData.reporterName || '-' }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">{{ $t('qa.bug.assignee') }}</span>
            <span class="meta-value">{{ bugPreviewData.assigneeName || '-' }}</span>
          </div>
          <div class="meta-item" style="grid-column: span 2;">
            <span class="meta-label">{{ $t('qa.testPlan.bug.requirement') }}</span>
            <span class="meta-value">{{ bugPreviewData.requirementTitle || '-' }}</span>
          </div>
          <div class="meta-item" style="grid-column: span 2;">
            <span class="meta-label">{{ $t('qa.testPlan.bug.case') }}</span>
            <span class="meta-value">{{ bugPreviewData.caseName || '-' }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">{{ $t('qa.testPlan.createTime') }}</span>
            <span class="meta-value">{{ bugPreviewData.createTime || '-' }}</span>
          </div>
          <div class="meta-item" v-if="bugPreviewData.closeReason">
            <span class="meta-label">{{ $t('qa.testPlan.bug.closeReason') }}</span>
            <span class="meta-value">{{ closeReasonText(bugPreviewData.closeReason) }}</span>
          </div>
        </div>

        <!-- 描述区 -->
        <div class="bug-preview-section">
          <div class="section-title">{{ $t('qa.testPlan.bug.description') }}</div>
          <div class="rich-text-preview" v-html="renderHtml(bugPreviewData.description, $t('qa.testPlan.noDescription'))"/>
        </div>

        <!-- 复现步骤区 -->
        <div class="bug-preview-section" v-if="bugPreviewData.reproduceSteps">
          <div class="section-title">{{ $t('qa.bug.reproduce') }}</div>
          <div class="rich-text-preview" v-html="renderHtml(bugPreviewData.reproduceSteps, $t('qa.testPlan.empty'))"/>
        </div>
      </div>

      <div class="bug-preview-footer">
        <Space>
          <Button @click="bugPreviewVisible = false">{{ $t('qa.testPlan.close') }}</Button>
          <Button type="primary" @click="handleEditBugFromPreview">{{ $t('qa.testPlan.action.edit') }}</Button>
        </Space>
      </div>
    </Drawer>

    <!-- BUG列表抽屉（某用例下的全部BUG） -->
    <Drawer
        :open="bugListDrawerVisible"
        :title="bugListDrawerTitle"
        :size="480"
        @close="bugListDrawerVisible = false"
    >
      <div v-if="bugListDrawerCaseId">
        <div
          v-for="record in caseList.filter(c => c.id === bugListDrawerCaseId)"
          :key="record.id"
        >
          <div v-if="record.bugList && record.bugList.length">
            <div
              v-for="bug in record.bugList"
              :key="bug.id"
              class="bug-drawer-item"
              @click="handlePreviewBug(bug.id)"
            >
              <div class="bug-drawer-header">
                <Tag :color="bugStatusColor(bug.status)" size="small">{{ bugStatusText(bug.status) }}</Tag>
                <span class="bug-drawer-code">{{ bug.bugCode }}</span>
                <span class="bug-drawer-severity" :style="{ color: severityTextColor(bug.severity) }">{{ severityText(bug.severity) }}</span>
              </div>
              <div class="bug-drawer-title" :title="bug.title">{{ bug.title }}</div>
            </div>
          </div>
          <Empty v-else :description="$t('qa.testPlan.noLinkedBugs')" />
        </div>
      </div>
    </Drawer>

    <!-- 测试点关联用例抽屉（复用 CaseSelectDrawer：模块树筛选 + 多选 + 确认，剔除已加入计划的用例） -->
    <CaseSelectDrawer
        v-model:visible="caseSelectVisible"
        :project-id="projectStore.getProjectId"
        :exclude-plan-id="planId"
        @confirm="handleCaseSelectConfirm"
    />

    <!-- 提BUG弹窗 -->
    <Modal
        class="qa-edit-modal"
        v-model:open="bugModalVisible"
        :title="bugFormIsEdit ? $t('qa.bug.edit') : $t('qa.testPlan.submitBug')"
        :width="960"
        @ok="handleConfirmBug"
        @cancel="bugModalVisible = false"
        :mask-closable="false"
    >
      <div class="modal-scroll-body">
        <Form :model="bugForm" layout="vertical">
          <!-- 关联信息（只读） -->
          <Divider orientation="left" style="margin-top: 0;">
            <span style="font-size: 14px; font-weight: 600; color: rgb(var(--primary-6));">{{ $t('qa.testPlan.bugSection.related') }}</span>
          </Divider>
          <Row :gutter="24">
            <Col :span="12">
              <FormItem :label="$t('qa.testPlan.bug.case')">
                <Input :value="bugFormCaseName" disabled/>
              </FormItem>
            </Col>
            <Col :span="12">
              <FormItem :label="$t('qa.testPlan.bug.requirement')">
                <Input :value="bugFormRequirementTitle || '-'" disabled/>
              </FormItem>
            </Col>
          </Row>

          <!-- 基本信息 -->
          <Divider orientation="left">
            <span style="font-size: 14px; font-weight: 600; color: rgb(var(--primary-6));">{{ $t('qa.testPlan.bugSection.basic') }}</span>
          </Divider>
          <FormItem :label="$t('qa.testPlan.bug.title')" required>
            <Input v-model:value="bugForm.title" :placeholder="$t('qa.testPlan.bug.titlePlaceholder')" size="large"/>
          </FormItem>

          <Row :gutter="24">
            <Col :span="8">
              <FormItem :label="$t('qa.bug.severity')">
                <Select v-model:value="bugForm.severity" :options="bugSeverityOptions"/>
              </FormItem>
            </Col>
            <Col :span="8">
              <FormItem :label="$t('qa.bug.priority')">
                <Select v-model:value="bugForm.priority" :options="bugPriorityOptions"/>
              </FormItem>
            </Col>
            <Col :span="8">
              <FormItem :label="$t('qa.bug.status')">
                <Select v-model:value="bugForm.status" :options="bugStatusOptions"/>
              </FormItem>
            </Col>
          </Row>

          <!-- 环境信息 -->
          <Divider orientation="left">
            <span style="font-size: 14px; font-weight: 600; color: rgb(var(--primary-6));">{{ $t('qa.testPlan.bugSection.env') }}</span>
          </Divider>
          <Row :gutter="24">
            <Col :span="8">
              <FormItem :label="$t('qa.testPlan.module')">
                <Select v-model:value="bugForm.moduleId" allow-clear :options="moduleSelectOptions" :placeholder="$t('qa.testPlan.moduleSelectPlaceholder')"/>
              </FormItem>
            </Col>
            <Col :span="8">
              <FormItem :label="$t('qa.testPlan.bug.environment')">
                <Select v-model:value="bugForm.environment" :options="bugEnvironmentOptions" :placeholder="$t('qa.testPlan.envPlaceholder')" allow-clear/>
              </FormItem>
            </Col>
            <Col :span="8">
              <FormItem :label="$t('qa.testPlan.bug.deadline')">
                <DatePicker v-model:value="bugForm.deadline" value-format="YYYY-MM-DD" :placeholder="$t('qa.testPlan.deadlinePlaceholder')"
                               style="width: 100%"/>
              </FormItem>
            </Col>
          </Row>

          <!-- 版本与复现 -->
          <Divider orientation="left">
            <span style="font-size: 14px; font-weight: 600; color: rgb(var(--primary-6));">{{ $t('qa.testPlan.bugSection.version') }}</span>
          </Divider>
          <Row :gutter="24">
            <Col :span="8">
              <FormItem :label="$t('qa.testPlan.bug.foundVersion')">
                <Input v-model:value="bugForm.foundVersion" :placeholder="$t('qa.testPlan.versionPlaceholder', { version: 'v1.0.0' })"/>
              </FormItem>
            </Col>
            <Col :span="8">
              <FormItem :label="$t('qa.testPlan.bug.fixedVersion')">
                <Input v-model:value="bugForm.fixedVersion" :placeholder="$t('qa.testPlan.versionPlaceholder', { version: 'v1.0.1' })"/>
              </FormItem>
            </Col>
            <Col :span="8">
              <FormItem :label="$t('qa.testPlan.bug.reproduceRate')">
                <Select v-model:value="bugForm.reproduceRate" :options="bugReproduceOptions" :placeholder="$t('qa.testPlan.reproduceRatePlaceholder')" allow-clear/>
              </FormItem>
            </Col>
          </Row>

          <!-- 详细描述 -->
          <Divider orientation="left">
            <span style="font-size: 14px; font-weight: 600; color: rgb(var(--primary-6));">{{ $t('qa.testPlan.bugSection.detail') }}</span>
          </Divider>
          <FormItem :label="$t('qa.testPlan.bug.description')">
            <RichEditor v-model="bugForm.description" :placeholder="$t('qa.testPlan.bug.descPlaceholder')" @uploaded="handleUploadedBugFile"/>
          </FormItem>
          <FormItem :label="$t('qa.bug.reproduce')">
            <RichEditor v-model="bugForm.reproduceSteps" :placeholder="$t('qa.testPlan.bug.reproducePlaceholder')" @uploaded="handleUploadedBugFile"/>
          </FormItem>

          <!-- 其他 -->
          <Divider orientation="left">
            <span style="font-size: 14px; font-weight: 600; color: rgb(var(--primary-6));">{{ $t('qa.testPlan.bugSection.other') }}</span>
          </Divider>
          <Row :gutter="24">
            <Col :span="12">
              <FormItem :label="$t('qa.testPlan.tags')">
                <Select v-model:value="bugForm.tags" mode="tags" :options="[]" :placeholder="$t('qa.testPlan.bug.tagsPlaceholder')" allow-clear style="width: 100%"/>
              </FormItem>
            </Col>
            <Col :span="12">
              <FormItem v-if="bugForm.status === 'CLOSED'" :label="$t('qa.testPlan.bug.closeReason')">
                <Select v-model:value="bugForm.closeReason" :options="bugCloseReasonOptions" :placeholder="$t('qa.testPlan.closeReasonPlaceholder')" allow-clear/>
              </FormItem>
            </Col>
          </Row>
          <FormItem :label="$t('qa.bug.assignee')">
            <Select
                v-model:value="bugForm.assigneeId"
                allow-clear
                show-search
                :filter-option="false"
                :options="userSelectOptions"
                :placeholder="$t('qa.testPlan.userSearchPlaceholder')"
                @search="handleSearchUser"
                @dropdown-visible-change="handleUserDropdownVisibleChange"
            />
          </FormItem>
        </Form>
      </div>
    </Modal>

  </div>
  <NoProjectPlaceholder v-else />
</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'TestPlanDetail' };
</script>

<script setup lang="ts">
import {ref, onMounted, onBeforeUnmount, computed, watch, nextTick, h} from 'vue';
import {useRoute, useRouter} from 'vue-router';
import {useI18n} from 'vue-i18n';
import {useDirtyGuard, confirmIfDirty} from '@/hooks/useDirtyGuard';
import {
  App, Button, Card, Col, DatePicker, Descriptions, DescriptionsItem, Divider, Drawer,
  Dropdown, Empty, Form, FormItem, Input, InputSearch, Modal, Popconfirm, Radio, RadioButton,
  RadioGroup, Row, Select, Space, Table, TabPane, Tabs, Tag, TextArea, Tooltip, Tree, TreeSelect,
  TypographyLink,
} from 'antdv-next';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import MindMapExec from './MindMapExec.vue';
import CaseMindMap from './CaseMindMap.vue';
import CaseSelectDrawer from '@/views/qa/review/components/CaseSelectDrawer.vue';
import BugDetailDrawer from '@/views/qa/bug/components/BugDetailDrawer.vue';
import RichEditor from '@/components/rich-editor/index.vue';
import NoProjectPlaceholder from '@/components/no-project-placeholder/index.vue';
import {getUserListByPage} from '@/api/MyApi/user';
import {deleteRichTextImages} from '@/api/MyApi/fileUpload';
import {useProjectStore} from '@/store';
import {
  getTestPlanDetail, addCasesToPlan, removeCaseFromPlan, updateCaseTestPoint,
  executePlanCase, batchExecutePlanCases, generateBugFromPlanCase, generatePlanReport,
  updateTestPlan, saveTestPlan, deleteTestPlan,
  getQaModuleList, getQaModuleTree,
  getBugDetail, updateBug,
  getRequirementList, getRequirementDetail, getTestCaseDetail,
  getTestPoints
} from '@/api/MyApi/qa';
import {parseJsonArray} from '@/utils/qa';

const route = useRoute();
const router = useRouter();
const projectStore = useProjectStore();
const {t} = useI18n();
const {message, modal} = App.useApp();

const planId = computed(() => Number(route.params.planId));

const loading = ref(false);
const planData = ref<any>({});
const caseList = ref<any[]>([]);

// 用例列表筛选
const caseFilterKeyword = ref('');
const caseFilterResult = ref('');
const caseFilterPriority = ref('');
const activeTab = ref('mindmap');
// 功能用例：列表/脑图 视图切换
const caseViewMode = ref<'list' | 'mindmap'>('list');
const mindMapRef = ref();

// ===== 测试规划脑图未保存拦截 =====
const isMindmapDirty = () => activeTab.value === 'mindmap' && !!mindMapRef.value?.isDirty?.();

// 1. tab 切换（脑图组件 v-if 销毁，未保存内容会丢，必须先确认）
const handleTabChange = (key: string | number) => {
  const k = String(key);
  if (k !== 'mindmap' && isMindmapDirty()) {
    confirmIfDirty(true, () => { activeTab.value = k; }, modal, t('qa.testPlan.mindmapDirtySwitch'));
    return;
  }
  activeTab.value = k;
};

useDirtyGuard(isMindmapDirty, t('qa.testPlan.mindmapDirtyLeave'));

// 左栏树：测试点/模块切换 + 联动筛选
const treeMode = ref<'testpoint' | 'module'>('testpoint');

// ===== 左侧树：可拖拽伸缩 + 拖拽隐藏（与用例列表一致） =====
const SIDEBAR_DEFAULT_WIDTH = 240;
const SIDEBAR_MIN_WIDTH = 200;
const SIDEBAR_MAX_WIDTH = 480;
const SIDEBAR_COLLAPSE_THRESHOLD = 20;

const windowWidth = ref(window.innerWidth);
const sidebarWidth = ref(SIDEBAR_DEFAULT_WIDTH);
// 窄屏（<992px）默认折叠侧栏，把空间让给列表
const isSidebarCollapsed = ref(window.innerWidth < 992);
const lastSidebarWidth = ref(SIDEBAR_DEFAULT_WIDTH);

// 侧栏最大宽度跟随浏览器窗口：不超过窗口的 40%，避免小屏下树把列表挤没
const sidebarMaxWidth = computed(() =>
    Math.max(SIDEBAR_MIN_WIDTH, Math.min(SIDEBAR_MAX_WIDTH, Math.floor(windowWidth.value * 0.4)))
);

const sideColStyle = computed(() => ({
  width: isSidebarCollapsed.value ? '0px' : `${sidebarWidth.value}px`,
  overflow: 'hidden',
}));

const collapseSidebar = () => {
  if (!isSidebarCollapsed.value) {
    lastSidebarWidth.value = Math.max(sidebarWidth.value, SIDEBAR_MIN_WIDTH);
  }
  isSidebarCollapsed.value = true;
  sidebarWidth.value = 0;
};

const expandSidebar = () => {
  isSidebarCollapsed.value = false;
  const expandedWidth = Math.round((lastSidebarWidth.value || SIDEBAR_DEFAULT_WIDTH) * 1.25);
  sidebarWidth.value = Math.min(expandedWidth, sidebarMaxWidth.value);
};

const handleWindowResize = () => {
  windowWidth.value = window.innerWidth;
};
onMounted(() => window.addEventListener('resize', handleWindowResize));
onBeforeUnmount(() => window.removeEventListener('resize', handleWindowResize));

// 窗口尺寸变化时：收窄侧栏不超过动态上限；窄屏自动折叠侧栏
watch(windowWidth, (w) => {
  if (sidebarWidth.value > sidebarMaxWidth.value) {
    sidebarWidth.value = sidebarMaxWidth.value;
  }
  if (w < 992 && !isSidebarCollapsed.value) {
    collapseSidebar();
  }
});

const startResizeSidebar = (e: MouseEvent) => {
  const startX = e.clientX;
  const wasCollapsed = isSidebarCollapsed.value;
  const startWidth = wasCollapsed ? 0 : sidebarWidth.value;
  let moved = false;

  const onMove = (ev: MouseEvent) => {
    if (Math.abs(ev.clientX - startX) > 3) moved = true;
    if (wasCollapsed) {
      isSidebarCollapsed.value = false;
    }
    const newWidth = startWidth + ev.clientX - startX;
    sidebarWidth.value = Math.min(Math.max(newWidth, 0), sidebarMaxWidth.value);
  };

  const onUp = () => {
    document.removeEventListener('mousemove', onMove);
    document.removeEventListener('mouseup', onUp);
    document.body.style.userSelect = '';

    if (!moved && wasCollapsed) {
      expandSidebar();
      return;
    }

    if (sidebarWidth.value <= SIDEBAR_COLLAPSE_THRESHOLD) {
      collapseSidebar();
    } else if (sidebarWidth.value < SIDEBAR_MIN_WIDTH) {
      sidebarWidth.value = SIDEBAR_MIN_WIDTH;
    }
  };

  document.addEventListener('mousemove', onMove);
  document.addEventListener('mouseup', onUp);
  document.body.style.userSelect = 'none';
};
const treeKeyword = ref('');
const testPointTreeData = ref<any[]>([]); // [{key,label,count}]
const selectedTreeKey = ref<number | string>(0); // 选中节点 id（0=全部）
// 受控展开：default-expand-all 只在挂载时计算一次，数据异步到达后不生效，改为数据到位后手动全展开
const treeExpandedKeys = ref<any[]>([]);

function expandAllTreeNodes() {
  const keys: any[] = [];
  const walk = (nodes: any[]) => nodes?.forEach(n => {
    const k = treeMode.value === 'testpoint' ? n.key : n.id;
    if (n.children?.length) {
      keys.push(k);
      walk(n.children);
    }
  });
  walk(filteredTreeData.value);
  treeExpandedKeys.value = keys;
}

// 树数据字段映射：测试点 {key,label,count} / 模块 {id,moduleName,caseCount,children}
const treeFieldNames = computed(() => treeMode.value === 'testpoint'
  ? { key: 'key', title: 'label', children: 'children' }
  : { key: 'id', title: 'moduleName', children: 'children' });

// 模块树：重算 caseCount 为计划内用例数（含子模块），getQaModuleList 返回的是项目用例数
// ponytail: O(n²) 每节点递归 collectSubModuleIds，模块数有限可接受，模块量大时改预计算
function recountModuleTree(nodes: any[]): any[] {
  return nodes.map(n => {
    const ids = collectSubModuleIds(moduleTreeData.value, n.id);
    return {
      ...n,
      caseCount: caseList.value.filter(c => c.moduleId != null && ids.has(c.moduleId)).length,
      children: n.children ? recountModuleTree(n.children) : [],
    };
  });
}

const filteredTreeData = computed(() => {
  const total = caseList.value.length;
  const kw = treeKeyword.value.trim().toLowerCase();
  if (treeMode.value === 'testpoint') {
    // 测试点挂在「全部测试点」根节点下，整棵树可折叠
    let children = testPointTreeData.value;
    if (kw) children = children.filter(n => (n.label || '').toLowerCase().includes(kw));
    return [{ key: 0, label: t('qa.testPlan.allTestPoints'), count: total, children }];
  }
  // 模块树
  const moduleNodes = recountModuleTree(moduleTreeData.value);
  const root: any = { id: 0, moduleName: t('qa.testPlan.allModules'), caseCount: total, children: moduleNodes };
  if (!kw) return [root];
  const filterNodes = (nodes: any[]): any[] => {
    const result: any[] = [];
    for (const n of nodes) {
      const c = n.children ? filterNodes(n.children) : [];
      if ((n.moduleName || '').toLowerCase().includes(kw) || c.length) result.push({ ...n, children: c });
    }
    return result;
  };
  return [{ ...root, children: filterNodes(moduleNodes) }];
});

const selectedTreeKeys = computed(() => [selectedTreeKey.value]);

// 加载测试点树（扁平，每个测试点一个节点，count=关联用例数）
async function loadTestPointTree() {
  if (!planId.value) return;
  const res: any = await getTestPoints(planId.value);
  if (res.code === 200) {
    testPointTreeData.value = (res.data?.testPoints || []).map((tp: any) => ({
      key: tp.id,
      label: tp.name || t('qa.testPlan.defaultTestPoint'),
      count: tp.cases?.length || 0,
    }));
  }
}

function onTreeModeChange() {
  selectedTreeKey.value = 0;
  treeKeyword.value = '';
  selectedCaseKeys.value = [];
  nextTick(expandAllTreeNodes);
}

function onTreeSelect(keys: any[]) {
  selectedTreeKey.value = keys && keys.length ? keys[0] : 0;
  selectedCaseKeys.value = [];
}

// 批量选择
const selectedCaseKeys = ref<any[]>([]);

const filteredCaseList = computed(() => {
  let list = caseList.value;
  // 左栏树联动筛选：0=全部不筛选；测试点按 testPointId，模块按 moduleId（含子树）
  if (selectedTreeKey.value !== 0) {
    if (treeMode.value === 'testpoint') {
      list = list.filter(c => c.testPointId === selectedTreeKey.value);
    } else {
      const modIds = collectSubModuleIds(moduleTreeData.value, selectedTreeKey.value);
      list = list.filter(c => c.moduleId != null && modIds.has(c.moduleId));
    }
  }
  const kw = caseFilterKeyword.value.trim().toLowerCase();
  if (kw) {
    list = list.filter(c => (c.caseName || '').toLowerCase().includes(kw) || (c.caseCode || '').toLowerCase().includes(kw));
  }
  if (caseFilterResult.value) {
    const r = caseFilterResult.value;
    list = list.filter(c => (r === 'UNEXECUTED' ? (!c.executeResult || c.executeResult === 'UNEXECUTED') : c.executeResult === r));
  }
  if (caseFilterPriority.value) {
    list = list.filter(c => c.priority === caseFilterPriority.value);
  }
  return list;
});

// 收集模块及其所有子模块 id（模块树联动需含子模块）
function collectSubModuleIds(nodes: any[], targetId: any): Set<number> {
  const ids = new Set<number>();
  const walk = (list: any[]) => {
    for (const n of list) {
      if (n.id === targetId) { collectAll(n, ids); return true; }
      if (n.children && walk(n.children)) return true;
    }
    return false;
  };
  const collectAll = (node: any, set: Set<number>) => {
    set.add(node.id);
    (node.children || []).forEach((c: any) => collectAll(c, set));
  };
  walk(nodes);
  return ids;
}

// 脑图联动：左栏树选中的用例 id 集合（仅树联动，不含关键字/结果/优先级筛选；0=全部不过滤）
const mindmapFilterIds = computed<Set<number> | null>(() => {
  if (selectedTreeKey.value === 0) return null;
  let list = caseList.value;
  if (treeMode.value === 'testpoint') {
    list = list.filter(c => c.testPointId === selectedTreeKey.value);
  } else {
    const modIds = collectSubModuleIds(moduleTreeData.value, selectedTreeKey.value);
    list = list.filter(c => c.moduleId != null && modIds.has(c.moduleId));
  }
  return new Set(list.map(c => c.testCaseId));
});

// 脑图根节点文案：模块模式选中模块时显示该模块名，否则固定「功能用例」
const findModuleName = (nodes: any[], id: any): string => {
  for (const n of nodes) {
    if (n.id === id) return n.moduleName;
    if (n.children) {
      const hit = findModuleName(n.children, id);
      if (hit) return hit;
    }
  }
  return '';
};
const mindmapRootLabel = computed(() => {
  if (treeMode.value === 'module' && selectedTreeKey.value !== 0) {
    return findModuleName(moduleTreeData.value, selectedTreeKey.value) || t('qa.testPlan.tab.cases');
  }
  if (treeMode.value === 'testpoint' && selectedTreeKey.value !== 0) {
    return testPointTreeData.value.find(n => n.key === selectedTreeKey.value)?.label || t('qa.testPlan.tab.cases');
  }
  return t('qa.testPlan.tab.cases');
});
// 脑图平铺：选中具体测试点/模块时该节点作为根、用例平铺；模块模式选全部模块时按模块分组
const mindmapFlat = computed(() => selectedTreeKey.value !== 0);
const mindmapGroupByModule = computed(() => treeMode.value === 'module' && selectedTreeKey.value === 0);
// 扁平化模块树给脑图分组用（空模块也要出节点）
const flatModuleList = computed(() => {
  const out: { id: number; moduleName: string }[] = [];
  const walk = (nodes: any[]) => nodes.forEach(n => {
    out.push({ id: n.id, moduleName: n.moduleName });
    if (n.children) walk(n.children);
  });
  walk(moduleOptions.value);
  return out;
});

// 计划用例 → 所属用例模块映射（测试点树接口不含 moduleId，脑图模块分组时回填）
const planCaseModuleMap = computed(() => {
  const map: Record<number, number> = {};
  caseList.value.forEach((c: any) => {
    if (c.id != null && c.moduleId != null) map[c.id] = c.moduleId;
  });
  return map;
});

const handleResetCaseFilter = () => {
  caseFilterKeyword.value = '';
  caseFilterResult.value = '';
  caseFilterPriority.value = '';
  selectedCaseKeys.value = [];
};

const planBugList = computed(() => {
  const bugs: any[] = [];
  const seen = new Set();
  caseList.value.forEach((c: any) => {
    if (c.bugList) {
      c.bugList.forEach((b: any) => {
        if (!seen.has(b.id)) {
          seen.add(b.id);
          bugs.push(b);
        }
      });
    }
  });
  return bugs;
});

const planHistoryList = computed(() => {
  return caseList.value
    .filter((c: any) => c.executeResult && c.executeResult !== 'UNEXECUTED')
    .sort((a: any, b: any) => {
      const ta = a.executeTime ? new Date(a.executeTime).getTime() : 0;
      const tb = b.executeTime ? new Date(b.executeTime).getTime() : 0;
      return tb - ta;
    });
});

const handleBatchExecute = async (result: string) => {
  if (selectedCaseKeys.value.length === 0) return;
  try {
    const res: any = await batchExecutePlanCases(planId.value, selectedCaseKeys.value.map(k => Number(k)), result);
    if (res.code === 200) {
      message.success(t('qa.testPlan.batchExecDone', { count: selectedCaseKeys.value.length }));
      selectedCaseKeys.value = [];
      await loadPlanDetail();
    } else {
      message.error(res.msg || t('qa.testPlan.batchExecFail'));
    }
  } catch (e: any) {
    console.error(e);
    message.error(e?.response?.data?.msg || t('qa.testPlan.batchExecFail'));
  }
};

const handleBatchRemove = async () => {
  if (selectedCaseKeys.value.length === 0) return;
  const ids = selectedCaseKeys.value.map(k => Number(k));
  try {
    for (const id of ids) {
      await removeCaseFromPlan(id);
    }
    message.success(t('qa.testPlan.batchRemoveDone', { count: ids.length }));
    selectedCaseKeys.value = [];
    await loadPlanDetail();
  } catch (e: any) {
    console.error(e);
    message.error(t('qa.testPlan.batchRemoveFail'));
    await loadPlanDetail();
  }
};

const handleClearSelection = () => {
  selectedCaseKeys.value = [];
};

// 脑图：双击用例集合节点 → 打开关联用例抽屉（复用 CaseSelectDrawer）
const caseSelectVisible = ref(false);
const currentTpId = ref<string>('');

const handleOpenCaseDrawer = (tpId: string) => {
  if (tpId === 'unassigned') {
    message.info(t('qa.testPlan.unassignedHint'));
    return;
  }
  currentTpId.value = tpId;
  caseSelectVisible.value = true;
};

// 关联用例确认：列表已剔除计划内用例，新选的加入计划，与已关联的合并后替换测试点
const handleCaseSelectConfirm = async (cases: any[]) => {
  const newIds = cases.map(c => c.id);
  if (newIds.length === 0) return;
  // 已关联用例不在抽屉列表，从缓存取回合并，避免 replaceTestPointCases 替换时清掉
  const existing = mindMapRef.value?.getTestPointCases?.(currentTpId.value) || [];
  const allIds = [...new Set([...existing.map((c: any) => c.testCaseId), ...newIds])];
  try {
    const res: any = await addCasesToPlan(planId.value, newIds);
    if (res.code !== 200) {
      message.error(res.msg || t('qa.testPlan.addToPlanFail'));
      return;
    }
  } catch (e: any) {
    console.error(e);
    message.error(e?.response?.data?.msg || t('qa.testPlan.addToPlanFail'));
    return;
  }
  // 替换测试点全部关联（已有+新选）→ saveTestPoints → loadTestPoints 刷新脑图节点数，handleSave 提示“保存成功”
  await mindMapRef.value?.replaceTestPointCases?.(currentTpId.value, allIds);
  await loadPlanDetail();
};

const moduleOptions = ref<any[]>([]);
const planModuleOptions = ref<any[]>([]);

// 模块树：list 接口返回扁平数据，本地按 parentId 组装层级（否则二级及以下模块渲染不出来）
const moduleTreeData = computed(() => {
  const build = (pid: number): any[] =>
    moduleOptions.value
      .filter((m: any) => (m.parentId || 0) === pid)
      .map((m: any) => ({ ...m, children: build(m.id) }));
  return build(0);
});

// 计划模块树：tree 接口直接返回嵌套结构，供编辑计划弹窗选择
const planModuleTreeData = computed(() => planModuleOptions.value);

// 数据到位后默认全展开（测试点树/模块树各自加载完成后）；注意必须在 moduleOptions 声明之后，否则 setup 期 TDZ
watch([testPointTreeData, moduleOptions], () => nextTick(expandAllTreeNodes));

// 预览
const previewVisible = ref(false);
const previewData = ref<any>({});
const previewSteps = computed(() => parseJsonArray<any>(previewData.value.testSteps));

// BUG预览
const bugPreviewVisible = ref(false);
const bugPreviewData = ref<any>({});

// BUG详情抽屉（复用BUG池同款组件）
const bugDetailVisible = ref(false);
const currentBugId = ref<number | null>(null);
const handleOpenBugDetail = (record: any) => {
  currentBugId.value = record.id;
  bugDetailVisible.value = true;
};

// BUG列表抽屉（某用例下的全部BUG）
const bugListDrawerVisible = ref(false);
const bugListDrawerTitle = ref('');
const bugListDrawerCaseId = ref<number | null>(null);

// 提BUG弹窗
const bugModalVisible = ref(false);
const bugForm = ref<any>({});
const bugFormIsEdit = ref(false);
const bugFormPlanCaseId = ref<number | null>(null);
const bugFormCaseName = ref('');
const bugFormRequirementTitle = ref('');
const initialBugFileIds = ref<Set<string>>(new Set());
const uploadedBugFileIds = ref<Set<string>>(new Set());
const requirementOptions = ref<any[]>([]);
const testCaseOptions = ref<any[]>([]);
const userOptions = ref<any[]>([]);
const userPage = ref({ current: 1, pageSize: 20, hasMore: true, keyword: '', loading: false });
const requirementPage = ref({ current: 1, pageSize: 20, hasMore: true, keyword: '', loading: false });
const testCasePage = ref({ current: 1, pageSize: 20, hasMore: true, keyword: '', loading: false });

// 富文本图片 fileId 提取
const extractFileIds = (html?: string): Set<string> => {
  if (!html) return new Set();
  const regex = /\/api\/file\/download\?fileId=([^"'\s&)]+)/g;
  const result = new Set<string>();
  let match;
  while ((match = regex.exec(html)) !== null) {
    result.add(decodeURIComponent(match[1]));
  }
  return result;
};

const collectBugFileIds = (): Set<string> => {
  const set = new Set<string>();
  extractFileIds(bugForm.value.description).forEach(id => set.add(id));
  extractFileIds(bugForm.value.reproduceSteps).forEach(id => set.add(id));
  return set;
};

const handleUploadedBugFile = (fileId: string) => {
  uploadedBugFileIds.value.add(fileId);
};


// 生成报告：落库快照并跳转报告详情页
const reportLoading = ref(false);
const handleGenerateReport = async () => {
  reportLoading.value = true;
  try {
    const res: any = await generatePlanReport(planId.value);
    if (res.code === 200 && res.data?.id) {
      router.push({ name: 'TestPlanReportDetail', params: { id: res.data.id } });
    } else {
      message.error(res.msg || t('qa.testPlan.generateReportFail'));
    }
  } catch (e: any) {
    console.error(e);
    message.error(e?.response?.data?.msg || t('qa.testPlan.generateReportFail'));
  } finally {
    reportLoading.value = false;
  }
};

const resultStats = computed(() => {
  const stats = { pass: 0, fail: 0, block: 0, na: 0, unexec: 0, total: caseList.value.length };
  caseList.value.forEach((c: any) => {
    if (c.executeResult === 'PASS') stats.pass++;
    else if (c.executeResult === 'FAIL') stats.fail++;
    else if (c.executeResult === 'BLOCK') stats.block++;
    else if (c.executeResult === 'NA') stats.na++;
    else stats.unexec++;
  });
  return stats;
});

const loadPlanDetail = async () => {
  if (!planId.value) return;
  loading.value = true;
  try {
    const res: any = await getTestPlanDetail(planId.value);
    if (res.code === 200 && res.data) {
      planData.value = res.data.plan || {};
      caseList.value = res.data.cases || [];
      loadTestPointTree(); // 异步刷新左栏测试点树
    }
  } catch (e) {
    console.error(e);
  } finally {
    loading.value = false;
  }
};

const loadModuleOptions = async () => {
  if (!projectStore.getProjectId) return;
  try {
    const res: any = await getQaModuleList(projectStore.getProjectId);
    moduleOptions.value = res.data || [];
  } catch (e) {
    console.error(e);
  }
};

const loadPlanModuleOptions = async () => {
  if (!projectStore.getProjectId) return;
  try {
    const res: any = await getQaModuleTree(projectStore.getProjectId, 'PLAN');
    planModuleOptions.value = res.data || [];
  } catch (e) {
    console.error(e);
  }
};

// 编辑/复制/删除计划
const editModalVisible = ref(false);
const editForm = ref<any>({});

const showEditModal = () => {
  editForm.value = {...planData.value, tags: planData.value.tags ? String(planData.value.tags).split(',').filter(Boolean) : []};
  editModalVisible.value = true;
};

const handleSaveEdit = async () => {
  if (!editForm.value.planName || editForm.value.planName.trim() === '') {
    message.warning(t('qa.testPlan.namePlaceholder'));
    return;
  }
  try {
    const payload = {...editForm.value};
    if (Array.isArray(payload.tags)) payload.tags = payload.tags.join(',');
    const res: any = await updateTestPlan(payload);
    if (res.code === 200) {
      message.success(t('qa.testPlan.saveSuccess'));
      editModalVisible.value = false;
      await loadPlanDetail();
    }
  } catch (e) {
    console.error(e);
  }
};

// 复制计划：新建副本并复制关联用例，成功后跳转副本详情（同列表页逻辑）
const handleCopyPlan = async () => {
  try {
    const newPlan = {
      projectId: planData.value.projectId,
      planName: `${planData.value.planName}${t('qa.testPlan.copySuffix')}`,
      description: planData.value.description,
      status: 'DRAFT',
      startTime: null,
      endTime: null,
    };
    const createRes: any = await saveTestPlan(newPlan);
    if (createRes.code !== 200 || !createRes.data?.id) {
      message.error(t('qa.testPlan.copyFail'));
      return;
    }
    const newPlanId = createRes.data.id;
    if (caseList.value.length > 0) {
      await addCasesToPlan(newPlanId, caseList.value.map((c: any) => c.testCaseId));
    }
    message.success(t('qa.testPlan.copySuccess'));
    router.push({ name: 'TestPlanDetail', params: { planId: newPlanId } });
  } catch (e) {
    console.error(e);
    message.error(t('qa.testPlan.copyFail'));
  }
};

const handleDeletePlan = async () => {
  try {
    const res: any = await deleteTestPlan(planId.value);
    if (res.code === 200) {
      message.success(t('qa.testPlan.deleteSuccess'));
      router.push({ name: 'TestPlan' });
    }
  } catch (e) {
    console.error(e);
  }
};

// 移除用例
const handleUnrelateTestPoint = async (record: any) => {
  try {
    const res: any = await updateCaseTestPoint(planId.value, record.id, null);
    if (res.code === 200) { message.success(t('qa.testPlan.exec.unbindSuccess')); await loadPlanDetail(); }
  } catch (e) { console.error(e); }
};

// 行内编辑执行结果：选择即保存（executeCase 后端不做结果值校验，直接落库并写执行历史）
const handleInlineExecute = async (record: any, result: string) => {
  try {
    const res: any = await executePlanCase(record.id, result);
    if (res.code === 200) {
      message.success(t('qa.testPlan.exec.recorded'));
      await loadPlanDetail();
    }
  } catch (e) {
    console.error(e);
    message.error(t('qa.testPlan.saveFail'));
  }
};

// 执行用例：跳转用例执行页
const goExecute = (record: any) => {
  router.push({ name: 'TestPlanExecute', params: { planId: planId.value }, query: { planCaseId: record.id } });
};

// 操作列：统一文字按钮模式，前2个常显，第3个起进「更多」下拉
interface PlanCaseOp {
  key: string;
  label: string;
  danger?: boolean;
  disabled?: boolean;
  permission?: string;
  handler: (record: any) => void;
}
// 取消关联用 modal.confirm，条件渲染在 opsFor 内按 testPointId 判断
const confirmUnrelateTestPoint = (record: any) => {
  modal.confirm({
    title: t('qa.testPlan.unrelateTitle'),
    content: t('qa.testPlan.unrelateConfirm'),
    okText: t('qa.testPlan.unrelateOk'),
    cancelText: t('qa.testPlan.unrelateCancel'),
    onOk: async () => {
      await handleUnrelateTestPoint(record);
    },
  });
};
const opsFor = (record: any): PlanCaseOp[] => {
  const ops: PlanCaseOp[] = [];
  if (record.testPointId) {
    ops.push({ key: 'unrelate', label: t('qa.testPlan.exec.unbind'), danger: true, handler: confirmUnrelateTestPoint });
  }
  ops.push({ key: 'execute', label: t('qa.testPlan.execute'), permission: 'qa:testplan:execute', handler: goExecute });
  return ops;
};
// 平铺规则：前2个固定平铺，其余进「更多」
const visibleOps = (record: any) => opsFor(record).slice(0, 2);
const overflowOps = (record: any) => opsFor(record).slice(2);
const overflowMenu = (record: any) => ({
  items: overflowOps(record).map(op => ({
    key: op.key,
    disabled: op.disabled,
    label: h('span', op.danger ? {style: 'color: #f53f3f'} : {}, op.label),
    onClick: () => guardAndRun(op, record),
  })),
});
const guardAndRun = (op: PlanCaseOp, record: any) => {
  if (op.disabled) return;
  op.handler(record);
};

const resultIconColor = (result: string) => {
  const map: Record<string, string> = { PASS: '#00b42a', FAIL: '#f53f3f', BLOCK: '#ff7d00', NA: '#86909c', UNEXECUTED: '#86909c' };
  return map[result] || '#86909c';
};
const executeResultOptions = computed(() => [
  { value: 'UNEXECUTED', label: t('qa.testPlan.result.unexecuted') },
  { value: 'PASS', label: t('qa.testPlan.result.success') },
  { value: 'FAIL', label: t('qa.testPlan.result.fail') },
  { value: 'BLOCK', label: t('qa.testPlan.result.block') },
]);

// 主表列定义（用例执行列表）
const columns = computed(() => [
  { title: t('qa.testCase.code'), dataIndex: 'caseCode', key: 'caseCode', width: 120, ellipsis: true },
  { title: t('qa.testCase.name'), dataIndex: 'caseName', key: 'caseName', width: 200, ellipsis: true },
  { title: t('qa.testPlan.testPoint'), dataIndex: 'testPointName', key: 'testPointName', width: 140, ellipsis: true },
  { title: t('qa.testPlan.caseLevel'), dataIndex: 'priority', key: 'priority', width: 80 },
  { title: t('qa.testPlan.tags'), dataIndex: 'tags', key: 'tags', width: 120, ellipsis: true },
  { title: t('qa.testPlan.createTime'), dataIndex: 'createTime', key: 'createTime', width: 180, ellipsis: true },
  { title: t('qa.testPlan.updateTime'), dataIndex: 'updateTime', key: 'updateTime', width: 180, ellipsis: true },
  { title: t('qa.testPlan.execResult'), dataIndex: 'executeResult', key: 'executeResult', width: 90, ellipsis: true },
  { title: t('qa.testPlan.module'), dataIndex: 'moduleName', key: 'moduleName', ellipsis: true },
  { title: t('qa.testPlan.bugCount'), key: 'bugCount', width: 80 },
  { title: t('qa.testPlan.creator'), dataIndex: 'createUserName', key: 'createUserName', width: 100, ellipsis: true },
  { title: t('qa.testPlan.executor'), dataIndex: 'executeUserName', key: 'executeUserName', width: 100, ellipsis: true },
  { title: t('qa.common.operation'), key: 'actions', width: 200, fixed: 'right' as const },
]);

const caseResultOptions = computed(() => [
  { value: 'UNEXECUTED', label: t('qa.testPlan.result.unexecuted') },
  { value: 'PASS', label: t('qa.testPlan.result.success') },
  { value: 'FAIL', label: t('qa.testPlan.result.fail') },
  { value: 'BLOCK', label: t('qa.testPlan.result.block') },
]);
const casePriorityOptions = computed(() => [
  { value: 'P0', label: 'P0' },
  { value: 'P1', label: 'P1' },
  { value: 'P2', label: 'P2' },
]);

const caseRowSelection = computed(() => ({
  selectedRowKeys: selectedCaseKeys.value,
  preserveSelectedRowKeys: true,
  onChange: (keys: any[]) => {
    selectedCaseKeys.value = keys;
  },
}));

// 缺陷列表子表列定义
const bugListColumns = computed(() => [
  { title: t('qa.bug.code'), dataIndex: 'bugCode', key: 'bugCode', width: 120, ellipsis: true },
  { title: t('qa.testPlan.exec.bugName'), dataIndex: 'title', key: 'bugTitle', width: 200, ellipsis: true },
  { title: t('qa.testPlan.bugStatusLabel'), dataIndex: 'status', key: 'status', width: 90, align: 'center' as const },
  { title: t('qa.testPlan.bugCaseCount'), dataIndex: 'caseCount', key: 'caseCount', width: 110, align: 'center' as const, ellipsis: true },
  { title: t('qa.testPlan.assignee'), dataIndex: 'assigneeName', key: 'assigneeName', width: 100, align: 'center' as const, ellipsis: true },
  { title: t('qa.testPlan.createTime'), dataIndex: 'createTime', key: 'createTime', width: 180, align: 'center' as const, ellipsis: true },
]);

// 执行历史子表列定义
const historyColumns = computed(() => [
  { title: t('qa.testCase.code'), dataIndex: 'caseCode', key: 'caseCode', width: 120, ellipsis: true },
  { title: t('qa.testCase.name'), dataIndex: 'caseName', key: 'caseName', width: 200, ellipsis: true },
  { title: t('qa.testPlan.execResult'), dataIndex: 'executeResult', key: 'historyResult', width: 90 },
  { title: t('qa.testPlan.executor'), dataIndex: 'executeUserName', key: 'executeUserName', width: 100, ellipsis: true },
  { title: t('qa.testPlan.execTime'), dataIndex: 'executeTime', key: 'executeTime', width: 180, ellipsis: true },
  { title: t('qa.testPlan.remark'), dataIndex: 'executeRemark', key: 'executeRemark', width: 200, ellipsis: true },
]);

// 弹窗/下拉选项
const planStatusEditOptions = computed(() => [
  { value: 'DRAFT', label: t('qa.testPlan.status.draft') },
  { value: 'READY', label: t('qa.testPlan.status.ready') },
  { value: 'RUNNING', label: t('qa.testPlan.status.running') },
  { value: 'COMPLETED', label: t('qa.testPlan.status.completed') },
]);
const bugSeverityOptions = computed(() => [
  { value: 'FATAL', label: t('qa.testPlan.severity.fatal') },
  { value: 'SERIOUS', label: t('qa.testPlan.severity.serious') },
  { value: 'NORMAL', label: t('qa.testPlan.severity.normal') },
  { value: 'TIPS', label: t('qa.testPlan.severity.tips') },
]);
const bugPriorityOptions = computed(() => [
  { value: 'URGENT', label: t('qa.testPlan.priority.urgent') },
  { value: 'HIGH', label: t('qa.testPlan.priority.high') },
  { value: 'MEDIUM', label: t('qa.testPlan.priority.medium') },
  { value: 'LOW', label: t('qa.testPlan.priority.low') },
]);
const bugStatusOptions = computed(() => [
  { value: 'NEW', label: t('qa.testPlan.bugStatus.new') },
  { value: 'CONFIRMED', label: t('qa.testPlan.bugStatus.confirmed') },
  { value: 'FIXING', label: t('qa.testPlan.bugStatus.fixing') },
  { value: 'FIXED', label: t('qa.testPlan.bugStatus.fixed') },
  { value: 'VERIFIED', label: t('qa.testPlan.bugStatus.verified') },
  { value: 'CLOSED', label: t('qa.testPlan.bugStatus.closed') },
  { value: 'REJECTED', label: t('qa.testPlan.bugStatus.rejected') },
]);
const bugEnvironmentOptions = computed(() => [
  { value: 'TEST', label: t('qa.testPlan.env.test') },
  { value: 'STAGING', label: t('qa.testPlan.env.staging') },
  { value: 'PROD', label: t('qa.testPlan.env.prod') },
]);
const bugReproduceOptions = computed(() => [
  { value: 'ALWAYS', label: t('qa.testPlan.reproduce.always') },
  { value: 'OFTEN', label: t('qa.testPlan.reproduce.often') },
  { value: 'SOMETIMES', label: t('qa.testPlan.reproduce.sometimes') },
  { value: 'RARE', label: t('qa.testPlan.reproduce.rare') },
]);
const bugCloseReasonOptions = computed(() => [
  { value: 'FIXED', label: t('qa.testPlan.closeReason.fixed') },
  { value: 'DUPLICATE', label: t('qa.testPlan.closeReason.duplicate') },
  { value: 'NOT_BUG', label: t('qa.testPlan.closeReason.notBug') },
  { value: 'CANNOT_REPRODUCE', label: t('qa.testPlan.closeReason.cannotReproduce') },
  { value: 'WONT_FIX', label: t('qa.testPlan.closeReason.wontFix') },
]);
const moduleSelectOptions = computed(() => moduleOptions.value.map((m: any) => ({ value: m.id, label: m.moduleName })));
const userSelectOptions = computed(() => userOptions.value.map((u: any) => ({ value: u.id, label: u.nickname || u.username })));

const tableScrollY = Math.max(240, window.innerHeight - 340);

// 打开提BUG弹窗（新增）
const handleGenerateBug = async (record: any) => {
  bugFormIsEdit.value = false;
  bugFormPlanCaseId.value = record.id;
  bugFormCaseName.value = record.caseCode + ' - ' + record.caseName;
  // 从用例带出模块和需求
  bugForm.value = {
    projectId: projectStore.getProjectId,
    title: '',
    severity: 'NORMAL',
    priority: 'MEDIUM',
    status: 'NEW',
    environment: 'TEST',
    moduleId: undefined,
    tags: [],
    description: '',
    reproduceSteps: '',
    requirementId: undefined,
    testCaseId: record.testCaseId,
    assigneeId: undefined,
  };
  initialBugFileIds.value = new Set();
  uploadedBugFileIds.value = new Set();
  // 尝试从用例详情补全模块和需求
  if (record.testCaseId) {
    try {
      const res: any = await getTestCaseDetail(record.testCaseId);
      if (res.code === 200 && res.data) {
        const tc = res.data;
        bugForm.value.moduleId = tc.moduleId;
        bugForm.value.requirementId = tc.requirementId;
        // 自动填充复现步骤：前置条件 + 测试步骤
        const steps: string[] = [];
        if (tc.preCondition) {
          steps.push(`【${t('qa.testCase.preCondition')}】\n${tc.preCondition}`);
        }
        const tcSteps = parseJsonArray<any>(tc.testSteps);
        if (tcSteps.length) {
          tcSteps.forEach((s: any, i: number) => {
            steps.push(`${t('qa.testCase.step')} ${i + 1}：${s.step}\n${t('qa.testCase.expected')}：${s.expected}`);
          });
        }
        bugForm.value.reproduceSteps = steps.join('\n\n');
        // 补全需求标题
        if (tc.requirementId) {
          const reqRes: any = await getRequirementDetail(tc.requirementId);
          if (reqRes.code === 200 && reqRes.data) {
            bugFormRequirementTitle.value = reqRes.data.title || '';
          }
        }
      }
    } catch (e) {
      console.error(e);
    }
  }
  // 预加载模块选项和用户选项
  await loadModuleOptions();
  handleSearchUser('');
  bugModalVisible.value = true;
};

// 提交BUG
const handleConfirmBug = async () => {
  if (!bugForm.value.title || bugForm.value.title.trim() === '') {
    message.warning(t('qa.testPlan.bug.titlePlaceholder'));
    return;
  }
  try {
    const payload = { ...bugForm.value };
    if (payload.tags && Array.isArray(payload.tags)) {
      payload.tags = payload.tags.join(',');
    }
    let res: any;
    if (bugFormIsEdit.value) {
      res = await updateBug(payload);
    } else {
      if (!bugFormPlanCaseId.value) {
        message.error(t('qa.testPlan.missingPlanCaseId'));
        return;
      }
      res = await generateBugFromPlanCase(bugFormPlanCaseId.value, payload);
    }
    if (res.code === 200) {
      message.success(bugFormIsEdit.value ? t('qa.testPlan.bug.updateSuccess') : t('qa.testPlan.bug.createSuccess'));
      // 计算并删除被移除的富文本图片
      const currentFileIds = collectBugFileIds();
      const allSessionFileIds = new Set<string>([...initialBugFileIds.value, ...uploadedBugFileIds.value]);
      const deletedFileIds = Array.from(allSessionFileIds).filter(id => !currentFileIds.has(id));
      uploadedBugFileIds.value.clear();
      if (deletedFileIds.length > 0) {
        deleteRichTextImages(deletedFileIds).catch(() => {
          // 图片删除失败不影响业务保存
        });
      }
      bugModalVisible.value = false;
      await loadPlanDetail();
    } else {
      message.error(res.msg || t('qa.testPlan.saveFail'));
    }
  } catch (e: any) {
    console.error(e);
    message.error(e?.response?.data?.msg || t('qa.testPlan.saveFail'));
  }
};

// 指派人搜索
const handleSearchUser = async (keyword?: string) => {
  userPage.value.current = 1;
  userPage.value.keyword = keyword || '';
  userOptions.value = [];
  try {
    const res: any = await getUserListByPage({
      projectId: projectStore.getProjectId ?? undefined,
      username: userPage.value.keyword || undefined,
      pageNum: userPage.value.current,
      pageSize: userPage.value.pageSize
    });
    const records = res.data?.records || res.data || [];
    userOptions.value = records;
    userPage.value.hasMore = records.length >= userPage.value.pageSize;
  } catch (e) {
    console.error(e);
  }
};

const handleUserDropdownVisibleChange = (visible: boolean) => {
  if (visible) {
    handleSearchUser('');
  }
};

const severityText = (severity: string) => {
  const map: Record<string, string> = { FATAL: t('qa.testPlan.severity.fatal'), SERIOUS: t('qa.testPlan.severity.serious'), NORMAL: t('qa.testPlan.severity.normal'), TIPS: t('qa.testPlan.severity.tips') };
  return map[severity] || severity;
};
const severityColor = (severity: string) => {
  const map: Record<string, string> = { FATAL: 'red', SERIOUS: 'orange', NORMAL: 'blue', TIPS: 'default' };
  return map[severity] || 'default';
};
const severityTextColor = (severity: string) => {
  const map: Record<string, string> = { FATAL: '#f53f3f', SERIOUS: '#ff7d00', NORMAL: '#165dff', TIPS: '#86909c' };
  return map[severity] || '#86909c';
};
const bugStatusText = (status: string) => {
  const map: Record<string, string> = {
    NEW: t('qa.testPlan.bugStatus.new'), CONFIRMED: t('qa.testPlan.bugStatus.confirmed'), FIXING: t('qa.testPlan.bugStatus.fixing'), FIXED: t('qa.testPlan.bugStatus.fixed'),
    VERIFIED: t('qa.testPlan.bugStatus.verified'), CLOSED: t('qa.testPlan.bugStatus.closed'), REJECTED: t('qa.testPlan.bugStatus.rejected')
  };
  return map[status] || status;
};
const bugStatusColor = (status: string) => {
  const map: Record<string, string> = {
    NEW: 'red', CONFIRMED: 'orange', FIXING: 'gold', FIXED: 'blue',
    VERIFIED: 'cyan', CLOSED: 'default', REJECTED: 'default'
  };
  return map[status] || 'default';
};
const environmentText = (env: string) => {
  const map: Record<string, string> = { TEST: t('qa.testPlan.env.test'), STAGING: t('qa.testPlan.env.staging'), PROD: t('qa.testPlan.env.prod') };
  return map[env] || env || '-';
};
const closeReasonText = (reason: string) => {
  const map: Record<string, string> = {
    FIXED: t('qa.testPlan.closeReason.fixed'), DUPLICATE: t('qa.testPlan.closeReason.duplicate'), NOT_BUG: t('qa.testPlan.closeReason.notBug'),
    CANNOT_REPRODUCE: t('qa.testPlan.closeReason.cannotReproduce'), WONT_FIX: t('qa.testPlan.closeReason.wontFix')
  };
  return map[reason] || reason || '-';
};
const reproduceRateText = (rate: string) => {
  const map: Record<string, string> = { ALWAYS: t('qa.testPlan.reproduce.always'), OFTEN: t('qa.testPlan.reproduce.often'), SOMETIMES: t('qa.testPlan.reproduce.sometimes'), RARE: t('qa.testPlan.reproduce.rare') };
  return map[rate] || rate || '-';
};

const handleOpenBugListDrawer = (record: any) => {
  bugListDrawerCaseId.value = record.id;
  bugListDrawerTitle.value = t('qa.testPlan.caseBugsTitle', { code: record.caseCode, count: record.bugList?.length || 0 });
  bugListDrawerVisible.value = true;
};

const handlePreviewBug = async (bugId: number) => {
  if (!bugId) return;
  try {
    const res: any = await getBugDetail(bugId);
    if (res.code === 200 && res.data) {
      bugPreviewData.value = res.data;
      bugPreviewVisible.value = true;
    }
  } catch (e) {
    console.error(e);
  }
};

// 从预览抽屉打开编辑BUG弹窗
const handleEditBugFromPreview = async () => {
  const bug = bugPreviewData.value;
  if (!bug || !bug.id) return;
  bugFormIsEdit.value = true;
  bugFormPlanCaseId.value = bug.planCaseId || null;
  bugFormCaseName.value = bug.caseName ? (bug.caseCode + ' - ' + bug.caseName) : '-';
  bugFormRequirementTitle.value = bug.requirementTitle || '-';
  bugForm.value = { ...bug };
  if (bugForm.value.tags && typeof bugForm.value.tags === 'string') {
    bugForm.value.tags = bugForm.value.tags.split(',').filter((t: string) => t.trim());
  } else {
    bugForm.value.tags = [];
  }
  initialBugFileIds.value = collectBugFileIds();
  uploadedBugFileIds.value = new Set();
  // 预加载模块选项和用户选项
  await loadModuleOptions();
  handleSearchUser('');
  bugPreviewVisible.value = false;
  bugModalVisible.value = true;
};

// 预览用例
const handlePreviewCase = (record: any) => {
  previewData.value = {...record};
  previewVisible.value = true;
};

const renderHtml = (content: string | undefined, defaultText?: string) => {
  const fallback = defaultText ?? t('qa.testPlan.empty');
  if (!content || content.trim() === '') return fallback;
  if (/<[a-z][\s\S]*?>/i.test(content)) return content;
  return content.replace(/\n/g, '<br>');
};

const caseTypeText = (type: string) => {
  const map: Record<string, string> = { FUNCTION: t('qa.testPlan.caseType.function'), API: t('qa.testPlan.caseType.api'), PERFORMANCE: t('qa.testPlan.caseType.performance'), COMPATIBILITY: t('qa.testPlan.caseType.compatibility'), SMOKE: t('qa.testPlan.caseType.smoke') };
  return map[type] || type;
};

const priorityColor = (priority: string) => {
  const map: Record<string, string> = { P0: 'red', P1: 'orange', P2: 'blue' };
  return map[priority] || 'default';
};

const resultColor = (result: string) => {
  const map: Record<string, string> = { PASS: 'green', FAIL: 'red', BLOCK: 'orange', NA: 'default', UNEXECUTED: 'default' };
  return map[result] || 'default';
};

const resultText = (result: string) => {
  const map: Record<string, string> = { PASS: t('qa.testPlan.result.success'), FAIL: t('qa.testPlan.result.fail'), BLOCK: t('qa.testPlan.result.block'), NA: t('qa.testPlan.result.na'), UNEXECUTED: t('qa.testPlan.result.unexecuted') };
  return map[result] || result;
};

// 执行结果小图标（与 resultColor 颜色体系一致）
const resultIcon = (result: string) => {
  const map: Record<string, string> = {
    PASS: 'icon-check-circle-fill',
    FAIL: 'icon-close-circle-fill',
    BLOCK: 'icon-exclamation-circle-fill',
    NA: 'icon-minus-circle-fill',
    UNEXECUTED: 'icon-clock-circle',
  };
  return map[result] || 'icon-clock-circle';
};

const statusText = (status: string) => {
  const map: Record<string, string> = { DRAFT: t('qa.testPlan.status.draft'), READY: t('qa.testPlan.status.ready'), RUNNING: t('qa.testPlan.status.running'), COMPLETED: t('qa.testPlan.status.completed') };
  return map[status] || status;
};

onMounted(() => {
  loadPlanDetail();
  loadModuleOptions(); // 左栏模块树
  loadPlanModuleOptions(); // 编辑计划弹窗的计划模块树
});
</script>

<style scoped lang="less">
.test-plan-detail-page {
  padding: 0 20px 20px;
  display: flex;
  flex-direction: column;
  height: var(--page-container-height, calc(100vh - 60px));
  gap: 16px;
}

.plan-info-card {
  flex: 0 0 auto;
}

.plan-header-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}
.plan-title {
  font-size: 18px;
  font-weight: 700;
  color: #1d2129;
}
.plan-progress-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 8px;
}
.plan-progress-text {
  font-size: 13px;
  color: #4e5969;
  white-space: nowrap;
}
.plan-progress-bar-bg {
  display: flex;
  width: 25%;
  height: 8px;
  background: #e5e6eb;
  border-radius: 4px;
  overflow: hidden;
  margin-top: 8px;
}
/* 占比条分段 */
.plan-progress-bar-bg .seg {
  height: 100%;
  transition: width 0.4s ease;
}
.seg-pass { background: #00b42a; }
.seg-fail { background: #f53f3f; }
.seg-block { background: #ff7d00; }
.seg-unexec { background: #c9cdd4; }

/* 主 tab 填满剩余高度（参考 testCase 标准模式），让测试规划脑图撞满屏 */
.plan-main-tabs {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.plan-main-tabs :deep(.ant-tabs-content-holder) {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}
.plan-main-tabs :deep(.ant-tabs-content) {
  height: 100%;
  min-height: 0;
  overflow: hidden;
}
.plan-main-tabs :deep(.ant-tabs-tabpane) {
  height: 100%;
}
.plan-main-tabs :deep(.ant-tabs-tabpane:not(.ant-tabs-tabpane-hidden)) {
  display: flex;
  flex-direction: column;
  overflow: auto;
}

/* tab 标题计数徽标（灰色） */
.tab-count-badge {
  display: inline-block;
  min-width: 20px;
  padding: 0 6px;
  margin-left: 4px;
  font-size: 12px;
  line-height: 18px;
  text-align: center;
  color: #4e5969;
  background: #e5e6eb;
  border-radius: 9px;
}

.text-ellipsis {
  display: inline-block;
  max-width: 120px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 顶部基础信息行 */
.plan-meta-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
  font-size: 13px;
  color: #86909c;
}
.plan-meta-item {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.plan-meta-label {
  color: #86909c;
}
.plan-meta-value {
  color: #1d2129;
}
.plan-meta-divider {
  color: #e5e6eb;
}

/* 统计卡片 */
.stats-row {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 12px;
  margin-bottom: 4px;
}
.stat-card {
  padding: 12px 16px;
  border-radius: 8px;
  background: #f7f8fa;
  position: relative;
  overflow: hidden;
  display: flex;
  align-items: center;
  gap: 12px;
}
.stat-left-bar {
  width: 4px;
  height: 36px;
  border-radius: 2px;
  flex-shrink: 0;
}
.stat-body {
  flex: 1;
  min-width: 0;
}
.stat-number {
  font-size: 22px;
  font-weight: 700;
  line-height: 1.2;
}
.stat-label {
  font-size: 12px;
  color: #86909c;
  margin-top: 2px;
}
.stat-progress-wrap {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  padding: 0 12px 6px;
}
.stat-progress-bg {
  height: 4px;
  background: rgba(0,0,0,0.06);
  border-radius: 2px;
  overflow: hidden;
}
.stat-progress-fill {
  height: 100%;
  border-radius: 2px;
  transition: width 0.4s ease;
}
.stat-total .stat-number { color: rgb(var(--primary-6)); }
.stat-total .stat-left-bar { background: rgb(var(--primary-6)); }
.stat-total .stat-progress-fill { background: rgb(var(--primary-6)); }
.stat-pass .stat-number { color: rgb(var(--success-6)); }
.stat-pass .stat-left-bar { background: rgb(var(--success-6)); }
.stat-pass .stat-progress-fill { background: rgb(var(--success-6)); }
.stat-fail .stat-number { color: rgb(var(--danger-6)); }
.stat-fail .stat-left-bar { background: rgb(var(--danger-6)); }
.stat-fail .stat-progress-fill { background: rgb(var(--danger-6)); }
.stat-block .stat-number { color: rgb(var(--warning-6)); }
.stat-block .stat-left-bar { background: rgb(var(--warning-6)); }
.stat-block .stat-progress-fill { background: rgb(var(--warning-6)); }
.stat-unexec .stat-number { color: #86909c; }
.stat-unexec .stat-left-bar { background: #c9cdd4; }
.stat-unexec .stat-progress-fill { background: #c9cdd4; }

/* 操作列图标 */
.op-icons {
  :deep(.ant-btn) {
    padding: 0 4px;
    font-size: 15px;
  }
}

/* BUG列表抽屉 */
.bug-drawer-item {
  padding: 12px 16px;
  border-bottom: 1px solid var(--color-border-2);
  cursor: pointer;
  transition: background 0.2s;
}
.bug-drawer-item:hover {
  background: var(--color-fill-2);
}
.bug-drawer-item:last-child {
  border-bottom: none;
}
.bug-drawer-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}
.bug-drawer-code {
  font-size: 13px;
  color: rgb(var(--primary-6));
  font-weight: 600;
}
.bug-drawer-severity {
  font-size: 12px;
  margin-left: auto;
}
.bug-drawer-title {
  font-size: 14px;
  color: #1d2129;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* BUG预览抽屉 */
.bug-preview-body {
  padding-bottom: 64px;
}
.bug-preview-title {
  font-size: 18px;
  font-weight: 600;
  color: #1d2129;
  line-height: 1.4;
  margin-bottom: 12px;
  word-break: break-all;
}
.bug-preview-tags {
  display: flex;
  gap: 8px;
  margin-bottom: 20px;
  flex-wrap: wrap;
}
.bug-preview-meta {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px 16px;
  padding: 16px;
  background: #f7f8fa;
  border-radius: 8px;
  margin-bottom: 20px;
}
.meta-item {
  display: flex;
  gap: 8px;
  font-size: 13px;
  line-height: 1.6;
}
.meta-label {
  color: #86909c;
  white-space: nowrap;
  flex-shrink: 0;
}
.meta-value {
  color: #1d2129;
  word-break: break-all;
}
.bug-preview-section {
  margin-bottom: 20px;
}
.section-title {
  font-size: 14px;
  font-weight: 600;
  color: rgb(var(--primary-6));
  margin-bottom: 10px;
  padding-left: 8px;
  border-left: 3px solid rgb(var(--primary-6));
}
.bug-preview-footer {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  padding: 16px;
  background: var(--color-bg-2);
  border-top: 1px solid var(--color-border-2);
  text-align: right;
}

.rich-text-preview {
  line-height: 1.6;
  :deep(p) { margin: 8px 0; }
  :deep(ul), :deep(ol) { padding-left: 20px; margin: 8px 0; }
  :deep(blockquote) { border-left: 4px solid #ccc; padding-left: 10px; color: #666; margin: 8px 0; }
  :deep(img) { max-width: 100%; }
  :deep(a) { color: rgb(var(--primary-6)); }
}
.qa-edit-modal {
  :deep(.ant-modal-body) {
    padding: 0;
  }
}
.modal-scroll-body {
  max-height: calc(80vh - 120px);
  overflow-y: auto;
  padding: 16px 20px;
}

/* 测试报告 */
.report-loading {
  display: flex;
  justify-content: center;
  align-items: center;
  padding: 80px 0;
}
.plan-report-body {
  max-height: 600px;
  overflow-y: auto;
  padding: 0 8px;
}
.report-header {
  text-align: center;
  margin-bottom: 24px;
  padding-bottom: 16px;
  border-bottom: 1px solid #e5e6eb;
}
.report-title {
  font-size: 20px;
  font-weight: 700;
  color: #1d2129;
  margin-bottom: 8px;
}
.report-meta {
  color: #86909c;
  font-size: 13px;
  display: flex;
  justify-content: center;
  gap: 16px;
  flex-wrap: wrap;
}
.report-desc {
  color: #4e5969;
  font-size: 13px;
  margin-top: 8px;
}
.report-section {
  margin-bottom: 24px;
}
.report-section-title {
  font-size: 15px;
  font-weight: 600;
  color: #1d2129;
  margin-bottom: 12px;
  padding-left: 10px;
  border-left: 3px solid rgb(var(--primary-6));
}
.report-stat-grid {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 12px;
  margin-bottom: 12px;
}
.report-stat-item {
  text-align: center;
  padding: 14px 8px;
  background: #f7f8fa;
  border-radius: 8px;
}
.report-stat-item.pass { background: #e8ffea; }
.report-stat-item.pass .report-stat-num { color: #00b42a; }
.report-stat-item.fail { background: #ffece8; }
.report-stat-item.fail .report-stat-num { color: #f53f3f; }
.report-stat-item.block { background: #fff7e8; }
.report-stat-item.block .report-stat-num { color: #ff7d00; }
.report-stat-item.unexec { background: #f2f3f5; }
.report-stat-item.unexec .report-stat-num { color: #86909c; }
.report-stat-num {
  font-size: 22px;
  font-weight: 700;
  color: #1d2129;
  line-height: 1.2;
}
.report-stat-label {
  font-size: 12px;
  color: #86909c;
  margin-top: 4px;
}
.report-rate-row {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  font-size: 13px;
  color: #4e5969;
  padding: 8px 0;
}
.report-bug-stats {
  display: flex;
  gap: 24px;
  flex-wrap: wrap;
}
.report-bug-group-title {
  font-size: 12px;
  color: #86909c;
  margin-bottom: 6px;
}
.report-bug-tags {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}
.report-bug-tag {
  display: inline-block;
  padding: 3px 10px;
  border-radius: 4px;
  font-size: 12px;
}
.report-bug-tag.tag-red { background: #ffece8; color: #f53f3f; }
.report-bug-tag.tag-orange { background: #fff7e8; color: #ff7d00; }
.report-bug-tag.tag-gray { background: #f2f3f5; color: #86909c; }
.text-ellipsis-cell {
  display: block;
  width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.report-executor-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.report-executor-item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  background: #f7f8fa;
  border-radius: 6px;
  font-size: 13px;
}
.report-executor-name {
  font-weight: 600;
  color: #1d2129;
}
.report-executor-count {
  color: #86909c;
}
.report-actions {
  display: flex;
  justify-content: flex-end;
  padding-top: 16px;
  border-top: 1px solid #e5e6eb;
  margin-top: 8px;
}

/* 图表 */
.report-chart-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  margin-bottom: 24px;
}
.report-chart-box {
  background: #f7f8fa;
  border-radius: 8px;
  padding: 12px;
}
.report-chart-title {
  font-size: 13px;
  font-weight: 600;
  color: #1d2129;
  margin-bottom: 8px;
  text-align: center;
}

/* 模块进度条 */
.module-progress-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  position: relative;
  height: 18px;
  background: #e5e6eb;
  border-radius: 9px;
  overflow: hidden;
  padding-right: 8px;
}
.module-progress-bar {
  height: 100%;
  background: rgb(var(--primary-6));
  border-radius: 9px;
  transition: width 0.4s ease;
}
.module-progress-bar.module-progress-good {
  background: #00b42a;
}
.module-progress-bar.module-progress-bad {
  background: #f53f3f;
}
.module-progress-text {
  font-size: 11px;
  color: #4e5969;
  font-weight: 600;
  white-space: nowrap;
  z-index: 1;
}
.module-bad {
  color: #f53f3f;
  font-weight: 600;
}

/* 用例筛选工具栏 */
/* 功能用例：列表/脑图 视图切换容器 */
.case-view-wrap {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
  height: 100%;
  position: relative;
}
.case-view-toggle {
  position: absolute;
  top: 8px;
  right: 10px;
  z-index: 10;
}
.case-mindmap-fill {
  flex: 1;
  min-height: 0;
}
/* ===== 左右分栏 + 伸缩分隔条（与用例列表一致） ===== */
.main-row {
  display: flex;
  flex: 1;
  min-height: 0;
  height: 100%;
  overflow: hidden;
}
.col {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}
.side-col {
  flex-shrink: 0;
  transition: none;
}
.content-col {
  flex: 1;
  min-width: 0;
}
.tree-card {
  flex: 1;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.tree-card :deep(.ant-card-body) {
  flex: 1;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.list-card {
  flex: 1;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.list-card :deep(.ant-card-body) {
  flex: 1;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.main-resizer {
  flex-shrink: 0;
  width: 6px;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: col-resize;
  background: transparent;
  user-select: none;
}
.main-resizer.is-collapsed {
  width: 4px;
  cursor: col-resize;
  background: transparent;
  border-right: 1px solid var(--color-border-2);
  position: relative;
}
.sidebar-expand-btn {
  position: absolute;
  left: 4px;
  top: 50%;
  transform: translateY(-50%);
  width: 20px;
  height: 48px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--color-bg-2);
  border: 1px solid var(--color-border-2);
  border-left: none;
  border-radius: 0 4px 4px 0;
  cursor: pointer;
  z-index: 10;
}
.sidebar-expand-btn:hover {
  background: var(--color-fill-2);
}
.sidebar-expand-icon {
  color: rgb(var(--primary-6));
  font-size: 14px;
}
.main-resizer:hover .resizer-line,
.main-resizer:active .resizer-line {
  background: rgb(var(--primary-6));
}
.resizer-line {
  width: 2px;
  height: 24px;
  border-radius: 1px;
  background: var(--color-border-2);
}
.case-tree-panel {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}
.tree-mode-switch {
  width: 100%;
  margin-bottom: 4px;
  padding: 0 4px;
  display: flex;
}
.tree-mode-switch :deep(.ant-radio-button-wrapper) {
  flex: 1;
  text-align: center;
}
.tree-search {
  margin-bottom: 4px;
  padding: 0 4px;
}
.case-tree-scroll {
  flex: 1;
  overflow: auto;
  min-height: 0;
  padding: 0 4px;
}
.case-tree-scroll :deep(.ant-tree-node-content-wrapper) {
  white-space: nowrap;
  flex: 1;
  min-width: 0;
}
/* 计数钉在整行最右侧：节点容器全宽 + 绝对定位，而不是跟在名称后面 */
.case-tree-scroll :deep(.ant-tree-treenode) {
  position: relative;
}
.tree-node-title-row {
  display: flex;
  align-items: center;
}
.tree-node-label {
  display: inline-block;
  max-width: 140px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  vertical-align: middle;
}
.tree-node-count {
  position: absolute;
  right: 8px;
  top: 50%;
  transform: translateY(-50%);
  color: #86909c;
  font-size: 12px;
}
.case-list-panel {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  min-height: 0;
}
.case-list-panel :deep(.ant-table) {
  flex: 1;
}

.case-filter-toolbar {
  display: flex;
  align-items: center;
  margin-bottom: 12px;
}

/* 批量操作工具栏 */
.batch-toolbar {
  display: flex;
  align-items: center;
  padding: 8px 12px;
  margin-bottom: 8px;
  background: #e8f3ff;
  border: 1px solid #bedaff;
  border-radius: 6px;
}
.batch-count {
  font-weight: 600;
  color: rgb(var(--primary-6));
  white-space: nowrap;
}

</style>
