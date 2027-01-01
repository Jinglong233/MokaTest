<template>
  <div class="scene-page" :class="{ 'api-compact': isApiScene }">
  <Breadcrumb :items="breadcrumbItems"/>
  <div class="scene-main-row">
      <!--    左侧目录树-->
      <div class="scene-col scene-side-col" :style="sideColStyle">
        <Card class="scene-card scene-folder-card">
          <div class="scene-tree-search-wrap">
            <div style="display: flex; align-items: center; gap: 6px;">
              <InputSearch
                  :placeholder="$t('scene.tree.searchPlaceholder')"
                  class="scene-tree-search"
                  style="flex: 1; min-width: 0"
                  v-model:value="searchKey"
              />
              <Tooltip v-if="!isApiScene && hasSceneCreatePermission" title="AI 浏览器生成场景" placement="bottom">
                <Button type="primary" ghost style="flex-shrink: 0" aria-label="AI 浏览器生成场景" @click="openAiBrowserModal()">
                  <template #icon><icon-robot/></template>
                </Button>
              </Tooltip>
            </div>
          </div>
          <SpaceCompact block class="scene-tree-actions">
            <Tooltip :title="$t('scene.tree.newFolder')">
              <Button style="flex: 1" @click="userAddOrUpdateFolder('新建')">
                <template #icon>
                  <icon-folder-add/>
                </template>
              </Button>
            </Tooltip>
            <Tooltip :title="$t('scene.tree.newScene')">
              <Button style="flex: 1" @click="userAddOrUpdateScene('新建')">
                <template #icon>
                  <icon-file/>
                </template>
              </Button>
            </Tooltip>
            <Tooltip :title="isExpandAll ? $t('scene.tree.expandAll') : $t('scene.tree.collapseAll')">
              <Button style="flex: 1" @click="handleSceneTreeExpand">
                <template #icon>
                  <icon-menu-fold v-if="isExpandAll"/>
                  <icon-menu-unfold v-if="!isExpandAll"/>
                </template>
              </Button>
            </Tooltip>
            <Tooltip :title="$t('scene.scene.export')">
              <Button style="flex: 1" @click="openExportSceneModal">
                <template #icon>
                  <icon-export/>
                </template>
              </Button>
            </Tooltip>
            <Tooltip :title="$t('scene.scene.import')">
              <Button style="flex: 1" @click="importScene">
                <template #icon>
                  <icon-import/>
                </template>
              </Button>
            </Tooltip>
          </SpaceCompact>
          <div class="tree-scroll-wrapper">
            <div style="height: 100%; overflow: auto;">
              <Tree :tree-data="treeData"
                    style="margin-top: 4px"
                    block-node
                    :selected-keys="[selectedScene]"
                    v-model:expanded-keys="expandedSceneKeys"
                    :draggable="draggableConfig"
                    @drop="onDrop"
                    @dragstart="isDragging = true"
                    @dragend="isDragging = false"
                    @select="selectScene"
                    :fieldNames="{
                key: 'id',
                title: 'name',
                }"
            >
              <template #switcherIcon="node">
                <icon-folder v-if="node.data?.sceneType === 'FOLDER'" style="font-size: 16px;"/>
              </template>
              <template #titleRender="node">
                <div class="scene-node-title-wrap">
                  <!-- 叶子节点没有展开槽，图标用绝对定位放进缩进槽，与目录节点图标对齐 -->
                  <icon-folder v-if="node.sceneType==='FOLDER' && !node.children?.length"
                               class="scene-node-leaf-icon"/>
                  <icon-desktop v-else-if="node.sceneType==='SCENE' && node.sceneCategory !== 'API'"
                                class="scene-node-leaf-icon"
                                style="color: #1677ff;"/>
                  <icon-code v-else-if="node.sceneType==='SCENE' && node.sceneCategory === 'API'"
                             class="scene-node-leaf-icon"
                             style="color: #00b42a;"/>
                  <Tooltip
                      :title="node.name"
                      placement="bottomRight"
                      :open="!isDragging && tooltipVisibleMap[node.id]"
                      @open-change="(open: boolean) => tooltipVisibleMap[node.id] = open"
                  >
                    <span class="scene-node-title">{{ node.name }}</span>
                  </Tooltip>
                  <Tag
                      v-if="node.sceneType === 'SCENE' && isAiDerivedScene(node)"
                      color="purple"
                      class="scene-node-derived-tag"
                  >{{ $t('scene.derive.derivedTag') }}</Tag>
                  <span class="node-extra-actions" v-if="node.id !== '0'">
                    <Dropdown :trigger="['click']" placement="bottomLeft"
                              :menu="{ items: buildNodeMenuItems(node) }"
                              @menu-click="(info) => handleNodeMenuClick(node, info)">
                      <Button type="text" size="small" class="node-extra-btn" @click.stop>
                        <template #icon>
                          <icon-more class="node-extra-icon"/>
                        </template>
                      </Button>
                    </Dropdown>
                  </span>
                </div>
              </template>
              </Tree>
            </div>
          </div>
        </Card>
      </div>
      <div
          class="scene-main-resizer"
          :class="{ 'is-collapsed': isSidebarCollapsed }"
          @mousedown="startResizeSidebar"
      >
        <div v-if="isSidebarCollapsed" class="sidebar-expand-btn">
          <icon-right class="sidebar-expand-icon"/>
        </div>
        <span v-else class="resizer-line"/>
      </div>
      <!--    中间场景步骤列表-->
      <Card
          class="scene-col scene-right-col"
          :styles="{ body: { flex: 1, display: 'flex', flexDirection: 'column', minHeight: 0, overflow: 'hidden', padding: 0 } }"
      >
        <AiDraftWorkbench
            ref="aiDraftWorkbenchRef"
            :default-parent-id="Number(currentEditFolder?.id || currentEditScene?.parentId || 0)"
            @saved="onAiBrowserSaved"
            @workspace-active-change="(v: boolean) => aiDraftPanelActive = v"
        />
        <template v-if="!aiDraftPanelActive">
        <template v-if="!currentEditScene?.id">
          <div class="scene-empty">
            <EmptyActionCard
                v-if="hasSceneCreatePermission"
                :title="$t('scene.tree.newScene')"
                :icon="isApiScene ? IconCode : IconDesktop"
                @click="userAddOrUpdateScene('新建')"
            />
            <div v-else class="scene-empty-tip">{{ $t('scene.empty.noEditPermission') }}</div>
          </div>
        </template>
        <template v-else>
          <!--      顶部场景数据-->
          <div class="scene-top-card">
            <div v-if="topSceneInfo && topSceneInfo.id != null && selectedScene!=null && selectedScene[0] != 0" class="scene-top-bar">
              <!-- 第一行：左侧名称/描述上下堆叠（点击图标就地编辑），右侧环境/场景工具 + 调试主操作 -->
              <div class="scene-top-main">
                <!-- 左列：名称（即标题）与描述上下堆叠，点击编辑图标就地编辑 -->
                <div class="scene-identity">
                  <div class="scene-name-row">
                    <TypographyParagraph
                        class="scene-name-text"
                        :editable="hasSceneUpdatePermission ? { onChange: handleTopSceneNameEdit } : false"
                    >{{ topSceneInfo.name }}</TypographyParagraph>
                    <Tag :color="topSceneInfo.sceneCategory === 'API' ? 'green' : 'blue'" class="scene-category-tag">
                      {{ topSceneInfo.sceneCategory === 'API' ? 'API' : 'UI' }}
                    </Tag>
                  </div>
                  <TypographyParagraph
                      class="scene-desc-text"
                      :class="{ 'is-empty': !topSceneInfo.description }"
                      :editable="hasSceneUpdatePermission ? { onChange: handleTopSceneDescEdit } : false"
                  >{{ topSceneInfo.description || $t('scene.top.descPlaceholder') }}</TypographyParagraph>
                </div>
                <div class="scene-tools">
                  <!-- 环境选择：API/UI 场景共用（UI 场景里的 HTTP/SQL 步骤执行时按环境合并 baseUrl/环境变量/数据库连接） -->
                  <Select
                      v-model:value="selectedEnvironmentId"
                      :placeholder="$t('scene.top.selectEnv')"
                      allow-clear
                      :disabled="!hasSceneUpdatePermission"
                      @change="onEnvironmentChange"
                      style="width: 140px;"
                  >
                    <SelectOption
                        v-for="env in envList"
                        :key="env.id"
                        :value="env.id"
                    >
                      {{ env.envName }}
                    </SelectOption>
                  </Select>
                  <!-- 环境配置入口：与 API 测试页同一个配置弹窗，关闭后刷新下拉选项 -->
                  <Tooltip :title="$t('scene.top.envConfig')">
                    <Button v-if="hasEnvConfigPermission" type="text" shape="circle" :aria-label="$t('scene.top.envConfig')" @click="envConfigVisible = true">
                      <icon-settings/>
                    </Button>
                  </Tooltip>
                  <Divider type="vertical" style="margin: 0 4px;"/>
                  <Button @click="openCommonFunctionDialog()">{{ $t('scene.top.commonFunction') }}</Button>
                  <Button @click="editSceneConfig()">{{ $t('scene.top.sceneConfig') }}</Button>
                </div>
                <div class="scene-debug-actions">
                  <Button danger @click="exit()" v-if="isDebugging" style="white-space: nowrap;">
                      <icon-record-stop/>
                      {{ $t('scene.top.stopDebug') }}
                  </Button>
                  <Button :color="isDebugging ? 'danger' : 'green'" variant="solid"
                            class="debug-main-btn"
                            @click="changeDebugStatus()"
                            :loading="(isDebugging && isApiScene) || pausePending">
                    <template #icon>
                      <icon-caret-right v-if="!isDebugging"/>
                      <icon-bug v-if="isDebugging && (debugStatus === '暂停' || debugStatus === '失败挂起')"/>
                      <icon-pause v-if="isDebugging && debugStatus === '运行中' && !pausePending"/>
                    </template>
                    <TypographyText>{{ debugButtonLabel }}</TypographyText>
                  </Button>
                  <!-- 调试结束后显示 Trace 回放入口 -->
                  <Button
                    v-if="!isDebugging && traceUrl"
                   
                    @click="openTraceViewer()"
                    style="white-space: nowrap;"
                  >
                    <template #icon>
                      <icon-play-arrow/>
                    </template>
                    {{ $t('scene.top.traceReplay') }}
                  </Button>
                </div>
              </div>
              <!-- 分割线在视图切换 Tab 顶部，通栏横贯卡片 -->
              <Divider class="scene-view-tabs-divider"/>
              <Tabs v-model:active-key="stepListShowModel" class="scene-view-tabs" :size="isApiScene ? 'small' : 'middle'">
                <TabPane key="list" :tab="$t('scene.top.listView')"/>
                <TabPane key="workflow" :tab="$t('scene.top.workflowView')"/>
              </Tabs>
            </div>
          </div>
          <!--      核心步骤列表-->
          <div v-if="stepListShowModel==='list'" class="scene-list-card">
            <div class="scene-list-head" v-if="currentEditScene && currentEditScene.id != null">
              <div class="scene-list-left">
                <div class="scene-list-title">{{ $t('scene.step.title') }}</div>
                <Checkbox
                    v-if="hasStepUpdatePermission || hasStepDeletePermission"
                    :checked="isAllStepsChecked"
                    :indeterminate="isStepsIndeterminate"
                    :disabled="mutationsLocked"
                    @change="toggleSelectAllSteps"
                >{{ $t('scene.export.selectAll') }}</Checkbox>
                <span v-if="checkedStepNode.length > 0" class="scene-selected-count">
                  {{ $t('scene.step.selectedCount', {count: checkedStepNode.length}) }}
                </span>
              </div>
              <div class="scene-list-extra">
                <Button v-if="showAdoptAllButton" type="primary" ghost style="margin-right: 8px;"
                        :loading="batchAdopting" :disabled="batchAdopting"
                        @click="handleAdoptAll">
                  {{ $t('scene.inline.adoptAll') }}
                </Button>
                <Button type="primary" v-if="stepDebugList && stepDebugList.length > 0 && !isApiScene"
                          @click="debugScreenShotDrawerVisible = true">{{ $t('scene.top.debugPreview') }}
                </Button>
                <!--              批量操作-->
                <Dropdown :trigger="['click']"
                          :menu="{ items: batchStepMenuItems }"
                          @menu-click="handleBatchStepMenuClick">
                  <Button :disabled="mutationsLocked || checkedStepNode.length === 0">
                    {{ $t('scene.step.batchOperation') }}&emsp;
                    <icon-down/>
                  </Button>
                </Dropdown>
              </div>
            </div>
            <div class="step-scroll-wrapper">
              <div class="step-scroll">
                <NestedComponent
                    v-if="sceneStepList.length>0"
                  :scene-id="currentEditScene?.id"
                  v-model="sceneStepList"
                  :is-debugging="isDebugging"
                  :is-api-scene="isApiScene"
                  :scene-environment-id="selectedEnvironmentId"
                  :debug-status="debugStatus"
                  :paused-failure-step-id="pausedFailureStepId"
                  @refreshSceneStepList="reloadSelectedScene"
                  @addAdjacentStep="addAdjacentStep"
                  @reloadStepInfo="clearAdjacentStepInfo"
                  @runFromStep="runApiSceneFromStep"
                  @runSingleStep="runApiSceneSingleStep"
                  @runUntilStep="runUntilStep"
                  v-model:checked-keys="checkedStepNode"
                  :step-debug-list="stepDebugList"
                  :ai-cards="aiInsightCards"
                  @ai-adopt="handleInlineAdopt"
                  @ai-adopt-patch-item="handleInlineAdoptPatchItem"
                  @ai-dismiss-patch-item="handleInlineDismissPatchItem"
                  @ai-ignore="handleInlineIgnore"
                  @ai-rollback="handleInlineRollback"
                  @ai-open-bug="handleInlineOpenBug"
                  @ai-retry-step="handleInlineRetryStep"
                  @ai-scope-change="handleInlineScopeChange"
              />
              <div v-else>
                <Empty v-if="currentEditScene!= null && currentEditScene.id!=null" :description="$t('scene.step.empty')"/>
                <div v-if="currentEditFolder!=null && currentEditFolder.id!=null" class="protocol-cards-container">
                  <div
                      class="protocol-card"
                      @click="userAddSubScene(currentEditFolder.id)"
                  >
                    <div class="icon-wrapper" :style="{ backgroundColor: 'rgba(168, 85, 247, 0.3)' }">
                      <component :is="h(IconCopy, { style: { color: '#FF914D', fontSize: '24px' } })" class="icon"/>
                    </div>
                    <div class="card-title">{{ $t('scene.tree.newScene') }}</div>
                  </div>
                </div>
                </div>
              </div>
            </div>
            <!--          底部添加步骤footer（宽度不足时自动收纳进「更多操作」）-->
            <div class="step-footer-card" v-if="currentEditScene!=null && currentEditScene.id!=null">
              <div class="footer-btn-bar" ref="footerBarRef">
                <template v-for="(action, index) in footerActions" :key="action.key">
                  <Dropdown v-if="action.children && index < visibleActionCount" :trigger="['click']" placement="top"
                            :menu="{ items: footerChildMenuItems(action) }"
                            @menu-click="(info) => runFooterChildAction(action, info)">
                    <Button :style="action.style">
                      <component :is="action.icon"/>
                      {{ action.label }}
                      <icon-down/>
                    </Button>
                  </Dropdown>
                  <Button v-else-if="index < visibleActionCount" :type="action.type" :style="action.style"
                            @click="action.onClick">
                    <component :is="action.icon"/>
                    {{ action.label }}
                  </Button>
                </template>
                <!-- 展示不下的步骤统一收纳 -->
                <Dropdown v-if="overflowActions.length > 0" :trigger="['click']" placement="top"
                          :menu="{ items: overflowMenuItems }"
                          @menu-click="handleOverflowMenuClick">
                  <Button>
                    <icon-more/>
                    {{ $t('scene.step.moreActions') }}
                    <icon-down/>
                  </Button>
                </Dropdown>
                <!-- 隐藏测量区：渲染全部按钮用于量宽，不参与布局 -->
                <div class="footer-measure-bar" ref="measureBarRef" aria-hidden="true">
                  <span v-for="action in footerActions" :key="'m-' + action.key" class="footer-measure-item">
                    <Button :type="action.type" :style="action.style">
                      <component :is="action.icon"/>
                      {{ action.label }}
                      <icon-down v-if="action.children"/>
                    </Button>
                  </span>
                  <span class="footer-measure-item footer-measure-more">
                    <Button>
                      <icon-more/>
                      {{ $t('scene.step.moreActions') }}
                      <icon-down/>
                    </Button>
                  </span>
                </div>
              </div>
            </div>

          </div>
          <div v-if="stepListShowModel==='workflow'" class="scene-workflow-card">
            <SceneWorkflowCanvas
                v-if="currentEditScene && currentEditScene.id != null"
                :scene-id="currentEditScene.id"
                :steps="sceneStepList"
                :is-debugging="isDebugging"
                :step-debug-list="stepDebugList"
                :is-api-scene="isApiScene"
                :scene-environment-id="selectedEnvironmentId"
                :debug-status="debugStatus"
                :paused-failure-step-id="pausedFailureStepId"
                :has-update-permission="hasStepUpdatePermission"
                :has-delete-permission="hasStepDeletePermission"
                @refresh="reloadSelectedScene"
                @dirty-change="hasDirtyWorkflowNodes = $event"
                @run-until-step="runUntilStep"
            />
          </div>
        </template>
        </template>
      </Card>

      <!--   步骤右侧编辑抽屉-->
      <StepDetailDraw
          :width="520"
          ref="stepDetailFormRef"
          v-model:visible="stepFormVisible"
          :title="getStepTypeChinese(currentStepDetail.stepType)"
          :form-fields="currentOperationFormConfig"
          :form-data="currentStepDetail"
          :show-setting-tab="showSettingTab"
          :scene-environment-id="selectedEnvironmentId"
          :submit-disabled="!hasStepCreatePermission"
          :disabled="!hasStepCreatePermission"
          @cancel="clearAdjacentStepInfo()"
          @submit="handleSubmit"
      />

      <!--   API/SQL 步骤「引入已有」来源选择器-->
      <ApiSourcePickerModal
          v-model:visible="apiSourcePickerVisible"
          :api-type="apiSourcePickerType"
          @select="handleApiSourcePicked"
      />

      <!--   环境配置弹窗（与 API 测试页同一个组件）-->
      <EvnConfig v-model="envConfigVisible" :team-id="teamStore.getTeamId"/>

    </div>


    <!--添加/编辑 目录对话框-->
    <Modal v-model:open="folderFormVisible" :title="$t('scene.modal.folderTitle', { mode: modalModeText })" @cancel="handleCancel"
             @ok="handleFolderOk">
      <Form ref="addOrUpdateFolderFormRef" :model="addOrUpdateFolderForm" :rules="addFormRules" :label-col="{ style: { width: '90px' } }">
        <FormItem name="parentId" :label="$t('scene.modal.parentFolder')" required>
          <TreeSelect
              :tree-data="selectableTreeNode"
              v-model:value="addOrUpdateFolderForm.parentId"
              :placeholder="$t('scene.modal.selectParentFolder')"
              :field-names="{value: 'id', label: 'name', children: 'children'}"
          >
          </TreeSelect>
        </FormItem>
        <FormItem name="name" :label="$t('scene.modal.folderName')" required>
          <Input v-model:value="addOrUpdateFolderForm.name"/>
        </FormItem>
      </Form>
    </Modal>

    <!--添加场景对话框-->
    <Modal v-model:open="sceneFormVisible" :title="$t('scene.modal.sceneTitle', { mode: modalModeText })" @cancel="handleSceneCancel"
             @ok="handleSceneOk">
      <Form ref="addOrUpdateSceneFormRef" :model="addOrUpdateSceneForm" :rules="addSceneFormRules" :label-col="{ style: { width: '90px' } }">
        <FormItem name="parentId" :label="$t('scene.modal.belongFolder')" required>
          <TreeSelect
              :tree-data="folderList"
              v-model:value="addOrUpdateSceneForm.parentId"
              :placeholder="$t('scene.modal.sceneFolderPlaceholder')"
              :field-names="{value: 'id', label: 'name', children: 'children'}"
          >
          </TreeSelect>
        </FormItem>
        <FormItem name="name" :label="$t('scene.modal.sceneName')" required>
          <Input v-model:value="addOrUpdateSceneForm.name"/>
        </FormItem>
        <FormItem name="description" :label="$t('scene.modal.sceneDesc')">
          <TextArea v-model:value="addOrUpdateSceneForm.description" allow-clear :maxlength="50" show-count
                      :auto-size="true"/>
        </FormItem>
      </Form>
    </Modal>

    <!--导入场景对话框-->
    <Modal v-model:open="importSceneVisible" @cancel="handleImportSceneCancel"
             :width="880"
             :style="{ maxWidth: 'calc(100vw - 32px)' }"
             :styles="{ body: { maxHeight: 'calc(100vh - 190px)', overflowY: 'auto', overflowX: 'hidden', padding: '12px 16px 8px' } }"
             :ok-button-props="{ disabled: !canSubmitImport }"
             @ok="handleImportSceneOk">
      <template #title>
        <Space>
          <icon-import style="color: #1677ff;"/>
          <span style="font-weight: 600;">{{ $t('scene.scene.import') }}</span>
        </Space>
      </template>

      <Form ref="importSceneFormRef" :model="importSceneForm" :rules="importSceneFormRules"
            layout="vertical" class="import-scene-form">
        <!-- 第一层：数据来源 -->
        <FormItem name="mode">
          <RadioGroup v-model:value="importSceneForm.mode" class="import-source-radio-group">
            <Radio v-if="props.sceneCategory === 'UI'" value="playwright">
              <div class="import-source-card">
                <icon-code class="import-source-icon"/>
                <div class="import-source-title">CRX</div>
                <div class="import-source-desc">{{ $t('scene.import.playwrightDesc') }}</div>
              </div>
            </Radio>
            <Radio v-if="props.sceneCategory === 'UI'" value="platform">
              <div class="import-source-card">
                <icon-desktop class="import-source-icon"/>
                <div class="import-source-title">MokatestRecord</div>
                <div class="import-source-desc">{{ $t('scene.import.recordDesc') }}</div>
              </div>
            </Radio>
            <Radio value="mokatest-json">
              <div class="import-source-card">
                <icon-file class="import-source-icon"/>
                <div class="import-source-title">{{ $t('scene.import.jsonTitle') }}</div>
                <div class="import-source-desc">{{ $t('scene.import.jsonDesc') }}</div>
              </div>
            </Radio>
          </RadioGroup>
        </FormItem>

        <!-- Mokatest 场景 JSON 模式 -->
        <template v-if="importSceneForm.mode === 'mokatest-json'">
          <!-- 第二层：所属目录 & 解析状态 -->
          <Row :gutter="16" class="import-config-row">
            <Col :span="12">
              <FormItem name="parentId" :label="$t('scene.modal.belongFolder')" required>
                <TreeSelect
                    :tree-data="folderList"
                    v-model:value="importSceneForm.parentId"
                    :placeholder="$t('scene.import.selectFolderPlaceholder')"
                    :field-names="{value: 'id', label: 'name', children: 'children'}"
                    style="width: 100%"
                >
                </TreeSelect>
              </FormItem>
            </Col>
            <Col :span="12">
              <FormItem :label="$t('scene.import.parseStatus')">
                <Alert
                    :type="importJsonSceneCount > 0 ? 'success' : 'warning'"
                    :show-icon="true"
                    :message="importJsonSceneCount > 0
                      ? $t('scene.import.parseSuccess', { count: importJsonSceneCount })
                      : $t('scene.import.parseEmpty')"
                />
              </FormItem>
            </Col>
          </Row>

          <!-- 第三层：拖拽上传区 -->
          <FormItem>
            <Upload
                class="import-json-uploader"
                v-model:file-list="importJsonFileList"
                :auto-upload="false"
                accept=".json"
                :max-count="1"
                :show-file-list="false"
                @change="onImportJsonFileChange"
            >
              <div v-if="!importJsonFileList?.length" class="import-drag-zone">
                <icon-cloud style="font-size: 40px; color: #1677ff;"/>
                <div class="import-drag-title">{{ $t('scene.import.dragTitle') }}</div>
                <div class="import-drag-desc">{{ $t('scene.import.dragDesc') }}</div>
              </div>
              <div v-else class="import-file-card">
                <div class="import-file-info">
                  <icon-file style="font-size: 24px; color: #1677ff;"/>
                  <div>
                    <div class="import-file-name">{{ importJsonFileList[0]?.name }}</div>
                    <div class="import-file-size">{{ formatFileSize(importJsonFileList[0]?.size) }}</div>
                  </div>
                </div>
                <Button type="text" danger @click.stop="clearImportJsonFile">
                  <template #icon>
                    <icon-delete/>
                  </template>
                </Button>
              </div>
            </Upload>
          </FormItem>
        </template>

        <!-- CRX 模式 -->
        <template v-if="importSceneForm.mode === 'playwright'">
          <Row :gutter="16" class="import-config-row">
            <Col :span="12">
              <FormItem name="parentId" :label="$t('scene.modal.belongFolder')" required>
                <TreeSelect
                    :tree-data="folderList"
                    v-model:value="importSceneForm.parentId"
                    :placeholder="$t('scene.import.selectFolderPlaceholder')"
                    :field-names="{value: 'id', label: 'name', children: 'children'}"
                    style="width: 100%"
                >
                </TreeSelect>
              </FormItem>
            </Col>
            <Col :span="12">
              <FormItem :label="$t('scene.import.formatNote')">
                <Alert type="warning" show-icon :message="$t('scene.import.crxFormat')"/>
              </FormItem>
            </Col>
          </Row>
          <FormItem name="CrxData" :label="$t('scene.import.crxData')" required>
            <TextArea
                v-model:value="importSceneForm.CrxData"
                :auto-size="{minRows: 7, maxRows: 10}"
                :placeholder="$t('scene.import.crxPlaceholder')"
                style="width: 100%; resize: none"
            />
          </FormItem>
          <Row :gutter="16">
            <Col :span="12">
              <FormItem name="name" :label="$t('scene.modal.sceneName')" required>
                <Input v-model:value="importSceneForm.name" :placeholder="$t('scene.import.sceneNamePlaceholder')"/>
              </FormItem>
            </Col>
            <Col :span="12">
              <FormItem name="description" :label="$t('scene.modal.sceneDesc')">
                <Input v-model:value="importSceneForm.description" :placeholder="$t('scene.import.sceneDescPlaceholder')"/>
              </FormItem>
            </Col>
          </Row>
        </template>

        <!-- MokatestRecord 模式 -->
        <template v-if="importSceneForm.mode === 'platform'">
          <Row :gutter="16" class="import-config-row">
            <Col :span="12">
              <FormItem v-if="recordSaveMode === 'new'" name="parentId" :label="$t('scene.modal.belongFolder')" required>
                <TreeSelect
                    :tree-data="folderList"
                    v-model:value="importSceneForm.parentId"
                    :placeholder="$t('scene.import.selectFolderPlaceholder')"
                    :field-names="{value: 'id', label: 'name', children: 'children'}"
                    style="width: 100%"
                >
                </TreeSelect>
              </FormItem>
              <FormItem v-else :label="$t('scene.import.targetScene')" required>
                <TreeSelect
                    :tree-data="appendSceneTreeData"
                    v-model:value="recordAppendSceneId"
                    :placeholder="$t('scene.import.selectScenePlaceholder')"
                    :field-names="{value: 'id', label: 'name', children: 'children'}"
                    style="width: 100%"
                />
              </FormItem>
            </Col>
            <Col :span="12">
              <FormItem :label="$t('scene.import.status')">
                <Alert
                    :type="recordSteps.length > 0 ? 'success' : 'info'"
                    :show-icon="true"
                    :message="recordSteps.length > 0
                      ? $t('scene.import.recordParseSuccess', { count: recordSteps.length })
                      : $t('scene.import.recordParseEmpty')"
                />
              </FormItem>
            </Col>
          </Row>
          <Row :gutter="16">
            <Col :span="12" class="record-import-left">
              <FormItem required>
                <template #label>
                  {{ $t('scene.import.recordImport') }}
                  <TypographyLink style="margin-left: 8px; font-size: 12px;" @click="recorderGuideVisible = true">
                    {{ $t('scene.import.noPlugin') }}
                  </TypographyLink>
                </template>
                <div class="record-import-uploader">
                  <RecordImportInline
                      ref="recordImportPanelRef"
                      :project-id="String(projectStore.getProjectId ?? '')"
                      @stepsChange="onRecordStepsChange"
                  />
                </div>
              </FormItem>
              <FormItem :label="$t('scene.import.saveMode')">
                <RadioGroup v-model:value="recordSaveMode" option-type="button">
                  <Radio value="new">{{ $t('scene.import.saveModeNew') }}</Radio>
                  <Radio value="append">{{ $t('scene.import.saveModeAppend') }}</Radio>
                </RadioGroup>
              </FormItem>
              <FormItem v-if="recordSaveMode === 'new'" name="name" :label="$t('scene.modal.sceneName')" required>
                <Input v-model:value="importSceneForm.name" :placeholder="$t('scene.import.sceneNamePlaceholder')"/>
              </FormItem>
              <FormItem name="description" :label="$t('scene.modal.sceneDesc')">
                <Input v-model:value="importSceneForm.description" :placeholder="$t('scene.import.sceneDescPlaceholder')"/>
              </FormItem>
            </Col>
            <Col :span="12" class="record-import-right">
              <RecordStepList
                  v-model:steps="recordSteps"
                  :warnings="recordWarnings"
                  list-height="300px"
              />
            </Col>
          </Row>
        </template>

        <!-- 三种模式共用：同步导入元素至元素库 -->
        <Divider style="margin: 4px 0 12px;"/>
        <FormItem>
          <Checkbox v-model:checked="syncElementsToLibrary">{{ $t('scene.import.syncElements') }}</Checkbox>
        </FormItem>
        <FormItem v-if="syncElementsToLibrary" :label="$t('scene.import.elementTargetFolder')">
          <TreeSelect
              :tree-data="elementFolderOptions"
              v-model:value="importElementParentId"
              :field-names="{value: 'id', label: 'elementName', children: 'children'}"
              style="width: 100%"
          >
          </TreeSelect>
        </FormItem>
      </Form>
    </Modal>

    <!-- 录制插件获取引导弹窗 -->
    <RecorderGuideModal v-model:visible="recorderGuideVisible"/>

    <!-- AI 派生场景弹窗 -->
    <AiSceneDeriveModal
        v-model:visible="deriveModalVisible"
        :source-scene="deriveSourceScene"
        :source-folder-name="deriveSourceFolderName"
        @saved="onDerivedSaved"
    />

    <!--导出场景弹窗：树形勾选-->
    <Modal v-model:open="exportSceneVisible" :title="$t('scene.scene.export')"
             :width="520"
             :ok-button-props="{ disabled: exportSceneCheckedKeys.length === 0 }"
             @ok="handleExportSceneOk"
             @cancel="handleExportSceneCancel">
      <div class="export-scene-dialog">
        <!-- 搜索 + 快捷选择 -->
        <div class="export-scene-toolbar">
          <Input v-model:value="exportSceneSearchKey" :placeholder="$t('scene.export.searchPlaceholder')" allow-clear>
            <template #prefix>
              <icon-search/>
            </template>
          </Input>
          <Button type="text" size="small" style="flex-shrink: 0;" @click="exportSceneSelectAll">{{ $t('scene.export.selectAll') }}</Button>
          <Button type="text" size="small" style="flex-shrink: 0;" @click="exportSceneCheckedKeys = []">{{ $t('scene.export.clearAll') }}</Button>
        </div>
        <!-- 固定高度树区域，弹窗大小不随内容变化 -->
        <div class="export-scene-tree-wrapper">
          <div style="height: 100%; overflow: auto;">
            <Tree
                v-if="filteredExportSceneTreeData.length > 0"
                :tree-data="filteredExportSceneTreeData"
                checkable
                check-strictly
                v-model:checked-keys="exportSceneCheckedKeys"
                v-model:expanded-keys="exportSceneExpandedKeys"
                :fieldNames="{
                  key: 'id',
                  title: 'name',
                }"
            >
              <template #titleRender="node">
                <span v-html="highlightExportSceneName(node.name)"></span>
              </template>
            </Tree>
            <Empty v-else :description="$t('scene.export.noMatch')"/>
          </div>
        </div>
        <div class="export-scene-footer">
          {{ $t('scene.export.selectedPrefix') }}<span class="export-scene-count">{{ exportSceneCheckedKeys.length }}</span>{{ $t('scene.export.selectedSuffix') }}
        </div>
      </div>
    </Modal>

    <DebugImageList :visible="debugScreenShotDrawerVisible" :image-list="stepDebugList"
                    @update:visible="cancelDebugImage"/>

    <!-- AI 诊断建议的「提 Bug」预填弹窗（仅用户点击步骤上的提 Bug 时打开） -->
    <AiBugCreateModal
        v-model:open="aiBugModalOpen"
        :card="aiBugTargetCard"
        :default-bug-env="defaultBugEnvForBug"
        @created="handleInlineBugCreated"
    />

    <Modal v-model:open="sceneConfigFormVisible" :title="$t('scene.config.title')"
             width="720px"
             @ok="handleSceneConfigOk">
      <Form
          style="width: 670px;"
          label-align="start"
          :label-col="{ style: { width: '120px' } }"
          ref="updateSceneConfigFormRef" :model="updateSceneConfigForm" :rules="updateSceneConfigFormRules">
        <Tabs :default-active-key="1"
              :styles="{ body: { height: '420px' }, content: { height: '100%' } }">
          <!-- ========== API场景 ========== -->
          <template v-if="isApiScene">
            <TabPane :key="1" :tab="$t('scene.config.tabHeader')">
              <ParameterTable ref="sceneHeaderTableRef" context="header" @change="onSceneConfigChange"/>
            </TabPane>
            <TabPane :key="2" :tab="$t('scene.config.tabCookie')">
              <ParameterTable ref="sceneCookieTableRef" context="cookie" @change="onSceneConfigChange"/>
            </TabPane>
            <TabPane :key="3" :tab="$t('scene.config.tabVariable')">
              <ParameterTable ref="sceneVarTableRef" context="variable" @change="onSceneConfigChange"/>
            </TabPane>
            <TabPane :key="4" :tab="$t('scene.config.tabAssert')">
              <AssertionTable ref="sceneAssertTableRef" @change="onSceneConfigChange"/>
            </TabPane>
          </template>
          <!-- ========== UI场景 ========== -->
          <template v-else>
            <TabPane :key="1" :tab="$t('scene.config.tabRun')">
              <FormItem name="sceneBrowserConfig.browserType" :label="$t('scene.config.browserType')" required>
                <Select v-model:value="updateSceneConfigForm.sceneBrowserConfig.browserType">
                  <SelectOption value="CHROME">{{ $t('scene.config.browser.chrome') }}</SelectOption>
                  <SelectOption value="EDGE">{{ $t('scene.config.browser.edge') }}</SelectOption>
                  <SelectOption value="FIREFOX">{{ $t('scene.config.browser.firefox') }}</SelectOption>
                  <SelectOption value="SAFARI">safari</SelectOption>
                  <SelectOption value="IE">{{ $t('scene.config.browser.ie') }}</SelectOption>
                </Select>
              </FormItem>
              <FormItem name="sceneBrowserConfig.runningType" :label="$t('scene.config.runningType')" required>
                <Select v-model:value="updateSceneConfigForm.sceneBrowserConfig.runningType">
                  <SelectOption value="NORMAL">{{ $t('scene.config.runMode.normal') }}</SelectOption>
                  <SelectOption value="HEADLESS">{{ $t('scene.config.runMode.headless') }}</SelectOption>
                </Select>
              </FormItem>
              <FormItem name="sceneBrowserConfig.windowMode" :label="$t('scene.config.windowMode')" required>
                <Select v-model:value="updateSceneConfigForm.sceneBrowserConfig.windowMode">
                  <SelectOption value="MAXIMIZE">{{ $t('scene.config.window.maximize') }}</SelectOption>
                  <SelectOption value="CUSTOMSIZE">{{ $t('scene.config.window.customSize') }}</SelectOption>
                </Select>
              </FormItem>
              <FormItem name="sceneBrowserConfig.deviceType" :label="$t('scene.config.deviceType')" required>
                <Select v-model:value="updateSceneConfigForm.sceneBrowserConfig.deviceType">
                  <SelectOption value="MOBILE">{{ $t('scene.config.device.mobile') }}</SelectOption>
                  <SelectOption value="PC">{{ $t('scene.config.device.pc') }}</SelectOption>
                </Select>
              </FormItem>
              <FormItem v-if="updateSceneConfigForm.sceneBrowserConfig.windowMode === 'CUSTOMSIZE'"
                           name="sceneBrowserConfig.windowSize" :label="$t('scene.config.windowSize')" required>
                <Input v-model:value="updateSceneConfigForm.sceneBrowserConfig.windowSize"/>
              </FormItem>
            </TabPane>
            <TabPane :key="2" :tab="$t('scene.config.tabStepCommon')">
              <FormItem name="setting.timeout" :label="$t('scene.config.timeout')" required>
                <InputNumber :precision="0" :controls="false" :min="0"
                                v-model:value="updateSceneConfigForm.setting.timeout">
                  <template #suffix>{{ $t('scene.config.seconds') }}</template>
                </InputNumber>
              </FormItem>
              <FormItem name="setting.preExecuteWaitingTime" :label="$t('scene.config.preWait')" required>
                <InputNumber :precision="0" :controls="false" :min="0"
                                v-model:value="updateSceneConfigForm.setting.preExecuteWaitingTime">
                  <template #suffix>{{ $t('scene.config.seconds') }}</template>
                </InputNumber>
              </FormItem>
              <FormItem name="setting.waitingTimeAfterExecution" :label="$t('scene.config.postWait')" required>
                <InputNumber :precision="0" :controls="false" :min="0"
                                v-model:value="updateSceneConfigForm.setting.waitingTimeAfterExecution">
                  <template #suffix>{{ $t('scene.config.seconds') }}</template>
                </InputNumber>
              </FormItem>
              <FormItem name="setting.screenshotConfiguration" :label="$t('scene.config.screenshot')" required>
                <Select v-model:value="updateSceneConfigForm.setting.screenshotConfiguration">
                  <SelectOption value="NOT_SCREENSHOT">{{ $t('scene.config.shot.none') }}</SelectOption>
                  <SelectOption value="SCREENSHOT">{{ $t('scene.config.shot.step') }}</SelectOption>
                  <SelectOption value="SCREENSHOT_EXCEPTION">{{ $t('scene.config.shot.exception') }}</SelectOption>
                </Select>
              </FormItem>
              <FormItem name="setting.errorHandlingStrategy" :label="$t('scene.config.errorStrategy')" required>
                <Select v-model:value="updateSceneConfigForm.setting.errorHandlingStrategy">
                  <SelectOption value="IGNORE">{{ $t('scene.config.err.ignore') }}</SelectOption>
                  <SelectOption value="STOP">{{ $t('scene.config.err.stop') }}</SelectOption>
                  <SelectOption value="RETRY" disabled>{{ $t('scene.config.err.retry') }}</SelectOption>
                </Select>
              </FormItem>
            </TabPane>
          </template>
        </Tabs>
      </Form>
    </Modal>

    <!-- 有未采纳 AI 修复建议时重新调试的确认弹窗 -->
    <Modal
        :open="pendingDebugModalVisible"
        :title="$t('scene.inline.unadoptedDebugTitle')"
        :width="540"
        :mask-closable="false"
        :keyboard="!pendingDebugApplying"
        @cancel="onPendingDebugModalCancel"
    >
      <p style="line-height: 1.7;">
        {{ $t('scene.inline.unadoptedDebugContent', { count: pendingDebugTargets.length, patchCount: pendingDebugPatchCount }) }}
      </p>
      <p v-if="pendingDebugLibCount > 0" style="color: #ff7d00; line-height: 1.6;">
        {{ $t('scene.inline.unadoptedDebugLibNote', { libCount: pendingDebugLibCount }) }}
      </p>
      <template #footer>
        <div style="display: flex; justify-content: flex-end; gap: 8px; flex-wrap: wrap;">
          <Button :disabled="pendingDebugApplying" @click="onPendingDebugModalCancel">
            {{ $t('scene.inline.debugCancel') }}
          </Button>
          <Button :disabled="pendingDebugApplying" @click="onUnadoptedDebugWithoutAdopt">
            {{ $t('scene.inline.debugWithoutAdopt') }}
          </Button>
          <Button type="primary" :loading="pendingDebugApplying" :disabled="!hasStepUpdatePermission"
                  @click="onUnadoptedAdoptAllAndDebug">
            {{ $t('scene.inline.adoptAllAndDebug') }}
          </Button>
        </div>
      </template>
    </Modal>

    <!--    公共函数对话框-->
    <CommonFunction :visible="commonFunctionVisible" @closeDialog="commonFunctionVisible = false"/>

    <ImportSceneStep v-model:visible="importStepDialogVisible" :tree-data="treeData"
                     :currentEditSceneId="currentEditScene?.id" @reloadStepList="reloadSelectedScene"/>

  </div>
</template>

<script lang="ts" setup>
import {IconComputer, IconCopy, IconCode, IconDesktop, IconFile, IconFolder, IconMore, IconRight} from '@/ui/icons';
import {computed, h, nextTick, onActivated, onBeforeUnmount, onMounted, reactive, ref, watch} from 'vue'
import {useI18n} from 'vue-i18n';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import EmptyActionCard from '@/components/empty-action-card/index.vue';
import {Scene} from "@/types/domain/Scene";
import { App, Alert, Badge, Button, Card, Checkbox, Col, Divider, Dropdown, Empty, Form, FormItem, Input, InputNumber, InputSearch, Modal, Radio, RadioGroup, Row, Select, SelectOption, Space, SpaceCompact, Tabs, TabPane, Tag, TextArea, Tooltip, Tree, TypographyLink, TypographyParagraph, TypographyText, Upload } from 'antdv-next';
import TreeSelect from '@/components/common/SafeTreeSelect.vue';
import {
  addScene,
  cpoyScene,
  deleteScene,
  exportScenes,
  getAllSceneList,
  getFolderList,
  getSceneById,
  importSceneInfo,
  importScenesJson,
  updateScene,
  updateSceneSetting,
  updateSort
} from "@/api/MyApi/scene";
import {SceneVO} from "@/types/vo/SceneVO";
import {getFolderList as getElementFolderList} from "@/api/MyApi/element";
import {ElementVO} from "@/types/vo/ElementVO";
import {
  addAdjacentTestStep,
  addStep,
  batchDelete,
  batchDisable,
  batchEnable,
  getStepList,
  getStepDetail,
  updateStep
} from "@/api/MyApi/step";
import {StepVO} from "@/types/vo/StepVO";
import {
  ApiRequest,
  Assert,
  Back,
  ClickForm,
  ClosePage,
  Dialog,
  Drag,
  ElementDomOperation,
  Extract,
  FileUpload,
  For,
  Forward,
  getStepConfig,
  Hover,
  IfAssert,
  Keyboard,
  OpenPage,
  Refresh,
  ScriptRequest,
  SqlRequest,
  SwitchIframe,
  SwitchTab,
  Wait,
  While
} from "@/schema/stepFormConfig/FormConfig";
import {closePageSchema} from "@/schema/operationSchema/browserOperation/closePageSchema";
import {keyboardInputSchema} from "@/schema/operationSchema/keyboardOperation/keyboardInputSchema";
import {assertSchema} from "@/schema/operationSchema/assertOperation/AssertSchema";
import {ifSchema} from "@/schema/operationSchema/ifOperation/IfSchema";
import {iframeSchema} from "@/schema/operationSchema/iframeOperation/iframeSchema";
import {clickSchema} from "@/schema/operationSchema/clickOperation/clickSchema";
import {switchTabSchema} from "@/schema/operationSchema/browserOperation/switchTabSchema";
import {SCHEMA_REGISTRY} from "@/schema/operationSchema";
import StepDetailDraw from "@/views/scene/component/StepDetailDraw.vue";
import {extractSchema} from "@/schema/operationSchema/extractOperation/extractSchema";
import {createStep, StepType} from "@/types/dto/StepDetailDTO";
import {TestStep} from "@/types/domain/TestStep";
import {waitFixedDurationSchema} from "@/schema/operationSchema/waitOperation/waitFixedDurationSchema";
import NestedComponent from "@/views/scene/component/NestedComponent.vue";
import ApiSourcePickerModal from "@/views/scene/component/ApiSourcePickerModal.vue";
import EvnConfig from "@/components/env-config/index.vue";
import {
  buildImportedStepData,
  buildNewHttpStepData,
  buildNewSqlStepData,
  type ApiStepSourceData
} from "@/views/scene/component/apiStepTemplate";
import {RecordUtilJsonFileParse} from "@/types/RecordUtilJsonFileParse";
import {applyLocatorHeal, applyLocatorHealItem, dismissLocatorHealItem, rollbackLocatorHeal} from "@/api/MyApi/locatorHeal";
import AiBugCreateModal from "@/views/scene/component/AiBugCreateModal.vue";
import {
  type AiInsightCard,
  type HealScope,
  applyPatchResult,
  getAdoptablePendingCards,
  markBugCreated,
  markCardApplied,
  markCardRestored,
  setCardApplying,
  setCardIgnored,
  setCardScope,
  upsertHealSuggested,
  upsertTriageResult,
} from "@/views/scene/aiAssistModel";
import {getStepTypeChinese} from "@/types/enum/StepType";
import DebugImageList from "@/views/scene/component/DebugImageList.vue";
// TODO: SceneFlow.vue 文件缺失，临时注释以恢复构建
import {onBeforeRouteLeave, useRoute, useRouter} from "vue-router";
import {useProjectStore} from "@/store";
import usePermission from "@/hooks/permission";
import CommonFunction from "@/views/scene/component/CommonFunction.vue";
import {AddAdjacentStepDTO} from "@/types/dto/other/AddAdjacentStepDTO";
import ImportSceneStep from "@/views/scene/component/ImportSceneStep.vue";
import RecordImportInline from "@/views/scene/component/RecordImportInline.vue";
import RecorderGuideModal from "@/components/recorder-guide/RecorderGuideModal.vue";
import RecordStepList from "@/views/scene/component/RecordStepList.vue";
import AiSceneDeriveModal from "@/views/scene/component/AiSceneDeriveModal.vue";
import AiDraftWorkbench from "@/views/scene/component/AiDraftWorkbench.vue";
import {isAiDerivedScene} from "@/api/MyApi/aiSceneDerive";
import SceneWorkflowCanvas from "@/views/scene/component/SceneWorkflowCanvas.vue";
import {useDebugStepLock} from "@/views/scene/component/useDebugStepLock";
import {useResizableSidebar} from "@/hooks/useResizableSidebar";
import { saveRecord, RecordStepDraft } from "@/api/MyApi/record";
import {getEnvList} from "@/api/MyApi/environment";
import {getUserInfo} from "@/api/MyApi/user";
import {getToken} from "@/utils/auth";
import {normalizeStepDetail} from "@/utils/stepDetail";
import {Environment} from "@/types/domain/api/Environment";
import useTeamStore from "@/store/modules/team";
import {RequestExecuteInfo} from "@/types/domain/api/requestModel/RequestExecuteInfo";
import ParameterTable from "@/views/apiManager/component/ParameterTable.vue";
import AssertionTable from "@/views/apiManager/component/AssertionTable.vue";

interface Props {
  sceneCategory: 'UI' | 'API';
  breadcrumbItems: string[];
}

const props = defineProps<Props>();

const { t } = useI18n();
const { message, modal } = App.useApp();

const isApiScene = computed(() => props.sceneCategory === 'API');
// ===== 左侧目录树：可拖拽伸缩 + 拖拽隐藏（与元素库共用 composable）=====
const {sidebarWidth, isSidebarCollapsed, sideColStyle, startResizeSidebar} = useResizableSidebar();

const projectStore = useProjectStore();
const teamStore = useTeamStore();
const permission = usePermission();

const hasSceneUpdatePermission = computed(() => permission.hasPermission('auto:scene:update'));
// 与 API 树一致：保留拖拽能力，但不显示拖拽把手图标
const draggableConfig = computed<any>(() =>
    hasSceneUpdatePermission.value ? { icon: false } : false
);
const hasSceneCreatePermission = computed(() => permission.hasPermission('auto:scene:create'));
// 环境配置入口：与 ApiDebugForm 同一口径（查看环境或查看全局变量即可打开，弹窗内编辑由 update 权限自控）
const hasEnvConfigPermission = computed(() =>
    permission.hasPermission('auto:env:view') || permission.hasPermission('auto:globalvar:view'));
const hasStepCreatePermission = computed(() => permission.hasPermission('auto:step:create'));
const hasStepUpdatePermission = computed(() => permission.hasPermission('auto:step:update'));
const hasStepDeletePermission = computed(() => permission.hasPermission('auto:step:delete'));

const commonFunctionVisible = ref(false);

// 步骤展示类型
const stepListShowModel = ref('list');

// 工作流视图是否有未保存的节点
const hasDirtyWorkflowNodes = ref(false);

// 编辑场景配置表单引用
const updateSceneConfigFormRef = ref();

// 调试截图对话框开关
const debugScreenShotDrawerVisible = ref(false);

// 步骤调试列表
const stepDebugList = ref<any[]>([]);

// 是否debug状态
const isDebugging = ref(false);

// 是否debug结束
const isDebugEnd = ref(true);

// debug状态
const debugStatus = ref('未运行');

// UI 场景调试失败挂起状态
const isPausedOnFailure = ref(false);
const pausedFailureStepId = ref<number | null>(null);

// 暂停请求已发送、等待当前步骤执行完成（边界暂停生效前的提示态）
const pausePending = ref(false);

// 「执行到此步骤」的目标步骤 id（用于到达后给出提示）
const runUntilTargetId = ref<number | null>(null);

// 调试结束后 trace 回放 URL（Playwright Trace Viewer），调试结束后由后端 WebSocket 推送
const traceUrl = ref('');

// 调试期间的步骤编辑锁定（运行中全锁；暂停/失败挂起仅未执行步骤可改）
const {mutationsLocked, isStepLocked} = useDebugStepLock({
  isDebugging,
  debugStatus,
  stepDebugList,
  pausedFailureStepId,
  isApiScene,
});

// 暂停倒计时（失败挂起 / 手动暂停共用）
const pauseCountdown = ref(0);
let pauseTimer: any = null;

const clearPauseTimer = () => {
  if (pauseTimer) {
    clearInterval(pauseTimer);
    pauseTimer = null;
  }
};

const formatPauseCountdown = (seconds: number) => {
  const m = Math.floor(seconds / 60).toString().padStart(2, '0');
  const s = Math.floor(seconds % 60).toString().padStart(2, '0');
  return `${m}:${s}`;
};

// 调试主按钮文案：状态机单点收口，避免并列 v-if 分支互相打架
const debugButtonLabel = computed(() => {
  if (!isDebugging.value) return t('scene.debug.start');
  if (isApiScene.value) return t('scene.debug.running');
  if (debugStatus.value === '运行中') {
    return pausePending.value ? t('scene.debug.pausePending') : t('scene.debug.pause');
  }
  if (debugStatus.value === '失败挂起') {
    return t('scene.debug.resumeRetry', { time: formatPauseCountdown(pauseCountdown.value) });
  }
  if (debugStatus.value === '暂停') {
    return t('scene.debug.resume', { time: formatPauseCountdown(pauseCountdown.value) });
  }
  return t('scene.debug.running');
});

const startPauseCountdown = (deadlineMs: number, onTimeout: () => void) => {
  clearPauseTimer();
  const calc = () => Math.max(0, Math.floor((deadlineMs - Date.now()) / 1000));
  pauseCountdown.value = calc();
  pauseTimer = setInterval(() => {
    pauseCountdown.value = calc();
    if (pauseCountdown.value <= 0) {
      clearPauseTimer();
      onTimeout();
    }
  }, 1000);
};

const sendContinueRetry = () => {
  console.log('[UI Debug] 发送继续重试命令 r, ws.readyState=', ws.value?.readyState);
  if (ws.value != null && ws.value.readyState === WebSocket.OPEN) {
    ws.value.send('r');
  }
  isPausedOnFailure.value = false;
  pausedFailureStepId.value = null;
  clearPauseTimer();
  debugStatus.value = '运行中';
};

const sendTerminateDebug = () => {
  console.log('[UI Debug] 挂起超时，发送终止命令 q, ws.readyState=', ws.value?.readyState);
  if (ws.value != null) {
    const socket = ws.value;
    try {
      if (socket.readyState === WebSocket.OPEN) {
        socket.send('q');
      }
    } catch (e) {
      // WebSocket 状态异常时忽略，直接关闭连接
    }
    // 主动关闭连接，触发后端 afterConnectionClosed -> forceStop()，确保浏览器被关闭
    if (socket.readyState === WebSocket.OPEN || socket.readyState === WebSocket.CLOSING) {
      socket.close();
    }
  }
  isPausedOnFailure.value = false;
  pausedFailureStepId.value = null;
  pausePending.value = false;
  runUntilTargetId.value = null;
  isDebugging.value = false;
  debugStatus.value = '未运行';
  clearPauseTimer();
};

// 打开 Playwright Trace Viewer 回放调试 trace
const openTraceViewer = () => {
  if (!traceUrl.value) return;
  // traceUrl 存的是 fileId，拼接后端代理 URL（带 CORS 头，通用方案）
  const apiBase = import.meta.env.VITE_API_BASE_URL || `${window.location.protocol}//${window.location.host}/`;
  const traceFileUrl = `${apiBase.replace(/\/$/, '')}/api/file/trace?fileId=${encodeURIComponent(traceUrl.value)}`;
  window.open(`https://trace.playwright.dev/?trace=${encodeURIComponent(traceFileUrl)}`, '_blank');
};


// 当前操作的表单配置
const currentOperationFormConfig = ref();

// 当前表单校验规则
const currentSchema = ref<any>(null);


// 动态表单引用
const stepDetailFormRef = ref();

// 搜索的场景
const searchKey = ref('');

// 当前选择的场景（场景的id）
const selectedScene = ref<number | null>(0);

// 编辑/添加 步骤开关
const stepFormVisible = ref(false);

// 当前步骤详情
const currentStepDetail = ref<StepType>({});

// 控制流步骤不需要设置/断言/关联提取标签页（仅 API 场景）
const showSettingTab = computed(() => {
  if (!isApiScene.value) return true;
  const controlStepTypes = ['FOR', 'WHILE', 'IF', 'WAIT'];
  return !controlStepTypes.includes(currentStepDetail.value?.stepType);
});

// 对话框的状态（新建/编辑）
const modalMode = ref<string>('');
// modalMode 内部值保持 '新建'/'编辑'（有多处逻辑判断），展示文案单独映射
const modalModeText = computed(() =>
    modalMode.value === '编辑' ? t('scene.modal.modeEdit') : t('scene.modal.modeCreate'));

// 当前编辑的目录
const currentEditFolder = ref<Scene>({});

// 当前编辑的场景
const currentEditScene = ref<Scene>({});

// 场景树引用
const sceneTreeRef = ref();
const expandedSceneKeys = ref<(string | number)[]>([]);

const collectSceneTreeKeys = (nodes: any[], out: (string | number)[] = []) => {
  (nodes || []).forEach((node) => {
    out.push(node.id);
    if (node.children?.length) collectSceneTreeKeys(node.children, out);
  });
  return out;
};

// 场景表单开关
const sceneFormVisible = ref(false);
// 目录表单开关
const folderFormVisible = ref(false);

// 新增/编辑 场景表单 引用
const addOrUpdateSceneFormRef = ref();

// 新增/编辑 场景表单
const addOrUpdateSceneForm = ref<Scene>({});

// 导入场景表单
const importSceneForm = ref<any>({
  mode: 'mokatest-json',
  name: '',
  parentId: 0,
  description: ''
});
// 导入场景表单引用
const importSceneFormRef = ref();

// Mokatest JSON 导入文件相关
const importJsonFileList = ref<any[]>([]);
const importJsonSceneData = ref<any>(null);

// 导出场景弹窗相关
const exportSceneVisible = ref(false);
const exportSceneCheckedKeys = ref<number[]>([]);
const exportSceneTreeData = computed(() => {
  const addDisabled = (nodes: any[]): any[] => {
    return nodes.map(node => ({
      ...node,
      disableCheckbox: node.sceneType === 'FOLDER',
      children: node.children ? addDisabled(node.children) : undefined
    }));
  };
  return addDisabled(treeData.value || []);
});

// 导出弹窗：搜索关键词、展开节点
const exportSceneSearchKey = ref('');
const exportSceneExpandedKeys = ref<number[]>([]);

// 搜索过滤后的导出树（复用 searchData 过滤逻辑，disableCheckbox 标记随节点保留）
const filteredExportSceneTreeData = computed(() => {
  if (!exportSceneSearchKey.value) return exportSceneTreeData.value;
  return searchData(exportSceneSearchKey.value, exportSceneTreeData.value);
});

// 收集树中所有文件夹节点 id（用于默认/搜索时展开）
const collectFolderIds = (nodes: any[]): number[] => {
  const ids: number[] = [];
  (nodes || []).forEach(n => {
    if (n.children && n.children.length > 0) {
      ids.push(n.id);
      ids.push(...collectFolderIds(n.children));
    }
  });
  return ids;
};

// 搜索时自动展开所有命中的目录，保证匹配节点可见
watch(exportSceneSearchKey, () => {
  exportSceneExpandedKeys.value = collectFolderIds(filteredExportSceneTreeData.value);
});

// 搜索命中文字高亮
const highlightExportSceneName = (name: string) => {
  const kw = exportSceneSearchKey.value?.trim();
  if (!kw || !name) return name;
  const escaped = kw.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  return String(name).replace(
      new RegExp(`(${escaped})`, 'gi'),
      '<span style="color: #1677ff; font-weight: 600;">$1</span>'
  );
};

// 全选当前过滤结果下的所有场景节点（不含目录）
const exportSceneSelectAll = () => {
  const ids: number[] = [];
  const collect = (nodes: any[]) => {
    (nodes || []).forEach(n => {
      if (n.sceneType !== 'FOLDER') ids.push(n.id);
      if (n.children) collect(n.children);
    });
  };
  collect(filteredExportSceneTreeData.value);
  exportSceneCheckedKeys.value = ids;
};

//  新增/编辑 目录表单 引用
const addOrUpdateFolderFormRef = ref();


// 编辑场景撇只表单
const updateSceneConfigForm = ref<any>({setting: {}, sceneBrowserConfig: {}});

// API场景环境配置
const sceneEnvConfig = ref<RequestExecuteInfo>(new RequestExecuteInfo());
const envList = ref<Environment[]>([]);
const currentSceneEnv = ref<Environment>({});
const sceneEnvVariablesText = ref('');

// 场景环境选择（API/UI 场景共用，存 apiSceneConfig.environmentId）
const selectedEnvironmentId = ref<number | undefined>(undefined);
const selectedEnvironmentName = computed(() => {
  if (!selectedEnvironmentId.value) return '';
  const env = envList.value.find((e: any) => e.id === selectedEnvironmentId.value);
  return env?.envName || '';
});

// API场景级配置（场景Header、场景Cookie、场景变量、场景断言）
const sceneHeaderTableRef = ref();
const sceneCookieTableRef = ref();
const sceneVarTableRef = ref();
const sceneAssertTableRef = ref();
const sceneConfigData = ref<any>({
  sceneHeaders: [],
  sceneCookies: [],
  sceneVariables: [],
  sceneAssertions: []
});

// 新增/编辑 目录表单
const addOrUpdateFolderForm = ref<Scene>({});

// 场景配置开关
const sceneConfigFormVisible = ref(false);

// 导入场景弹窗开关
const importSceneVisible = ref(false);

// 录制导入内联面板引用
const recordImportPanelRef = ref<InstanceType<typeof RecordImportInline> | null>(null);

// MokatestRecord 模式下的录制步骤与解析警告
const recordSteps = ref<RecordStepDraft[]>([]);
const recordWarnings = ref<string[]>([]);

// 录制导入保存方式：new=新建场景，append=追加到已有场景（继续录制）
const recordSaveMode = ref<'new' | 'append'>('new');
const recordAppendSceneId = ref<number | null>(null);

// 导入弹窗：同步导入元素至元素库（默认勾选），元素目标目录默认「与场景同目录」(-1)
const syncElementsToLibrary = ref(true);
const importElementParentId = ref<number>(-1);
const elementFolderTree = ref<ElementVO[]>([]);
// 幂等键：每次打开导入弹窗生成一次，同一次表单提交期间不变
const importBatchId = ref('');

// 元素目标目录选项：首项为「与场景同目录」（不传 elementParentId）
const elementFolderOptions = computed(() => [
  {id: -1, elementName: t('scene.import.sameAsSceneFolder'), children: elementFolderTree.value}
]);

// 追加录制：可选场景树（仅场景节点可选，目录仅作层级展示）
const appendSceneTreeData = computed(() => {
  const loop = (nodes: any[]): any[] => (nodes || [])
      .map((n) => ({
        ...n,
        disabled: n.sceneType === 'FOLDER',
        children: n.children ? loop(n.children) : undefined,
      }))
      .filter((n) => n.sceneType === 'SCENE' || (n.children && n.children.length > 0));
  return loop(sceneTree.value);
});

// 勾选同步时生效的目标目录（-1 = 与场景同目录，不传后端）
const effectiveElementParentId = computed(() =>
    (syncElementsToLibrary.value && importElementParentId.value !== -1)
        ? importElementParentId.value
        : undefined);


// 场景树列表
const sceneTree = ref<SceneVO[]>([]);

// 目录树列表
const folderList = ref<SceneVO[]>([]);

// 是否相邻步骤添加的标识
const isAdjacentStepAdd = ref<boolean>(false);

// 添加 相邻步骤 关联的步骤 （也就是给哪个步骤添加相邻id）
const adjacentTargetStepId = ref<string>('');

// 是否是添加子步骤类的相邻步骤
const isAddChildStep = ref<boolean>(false);

// 选中的树节点
const checkedStepNode = ref<number[]>([]);

// 导入步骤对话框可见性标识
const importStepDialogVisible = ref(false);
// 录制插件获取引导弹窗
const recorderGuideVisible = ref(false);

const clearAllSelectSceneInfo = () => {
  // 场景步骤列表清空
  sceneStepList.value = []
  // 当前场景清空
  currentEditScene.value = {};
  // 当前所选的目录清空
  currentEditFolder.value = {};
  // 顶部信息也清空
  topSceneInfo.value = {};
  // 清空勾选的数据
  checkedStepNode.value = [];
  // 搜索值清空
  searchKey.value = '';
  selectedScene.value = 0;
  // 默认展开
  isExpandAll.value = true;

}


const sortSceneTree = (nodes: SceneVO[] = []): SceneVO[] =>
    [...nodes]
        .sort((a, b) => (Number(a.sort ?? 0) - Number(b.sort ?? 0)) || (Number(a.id ?? 0) - Number(b.id ?? 0)))
        .map((node) => (node.children ? {...node, children: sortSceneTree(node.children)} : node));

const sortElementFolderTree = (nodes: ElementVO[] = []): ElementVO[] =>
    [...nodes]
        .sort((a, b) => (Number(a.sort ?? 0) - Number(b.sort ?? 0)) || (Number(a.id ?? 0) - Number(b.id ?? 0)))
        .map((node) => (node.children ? {...node, children: sortElementFolderTree(node.children)} : node));

const reloadSceneTree = async () => {
  const projectId = projectStore.getProjectId;
  const result = await getAllSceneList(projectId, props.sceneCategory);
  sceneTree.value = sortSceneTree(result.data || []);
}


const reloadFolderLIst = async () => {
  const projectId = projectStore.getProjectId;
  const result = await getFolderList(projectId, props.sceneCategory);
  folderList.value = sortSceneTree(result.data || []);
}


const reloadSelectedScene = async () => {
  // 锁定本次加载的场景 id：避免加载过程中 selectedScene 被外部清空，后续 getStepList 用错 id
  const sceneId = Number(selectedScene.value);
  if (!sceneId) {
    // 如果selectedScene.value是0，就说明他是根目录
    return;
  }
  // 切换场景时清空调试结果，同一场景重新加载（保存/新增/排序）则保留
  const isSwitchingScene = currentEditScene.value?.id != null && Number(currentEditScene.value.id) !== sceneId;
  if (isSwitchingScene) {
    stepDebugList.value = [];
  }
  // 重新加载场景时重置调试状态，避免步骤列表变更后出现所有步骤加载中；
  // 但在“失败挂起”等待重试/“手动暂停”等待继续期间保持状态，避免重试/继续按钮消失（切场景除外）
  if (!(isPausedOnFailure.value || debugStatus.value === '暂停') || isSwitchingScene) {
    isDebugging.value = false;
    debugStatus.value = '未运行';
    clearPauseTimer();
    pausePending.value = false;
    runUntilTargetId.value = null;
    isPausedOnFailure.value = false;
    pausedFailureStepId.value = null;
  }

  const {data} = await getSceneById(sceneId);
  if (!data) {
    message.warning(t('scene.message.sceneNotFound', { id: sceneId }));
    currentEditScene.value = {};
    sceneStepList.value = [];
    topSceneInfo.value = {};
    return;
  }
  currentEditScene.value = data;
  // 获取步骤列表
  const result = await getStepList(sceneId);

  sceneStepList.value = result.data;
  topSceneInfo.value = data;
  // 加载环境列表并初始化环境选择
  await initSceneEnvironment();
}

// 初始化场景环境选择
const initSceneEnvironment = async () => {
  await loadEnvironmentList();
  if (currentEditScene.value?.sceneSetting) {
    try {
      const setting = JSON.parse(currentEditScene.value.sceneSetting);
      selectedEnvironmentId.value = setting.apiSceneConfig?.environmentId || undefined;
    } catch (e) {
      selectedEnvironmentId.value = undefined;
    }
  }
}

const router = useRouter();
const route = useRoute();
onMounted(async () => {
  // 场景树与目录互不依赖：并行加载，单个失败不阻塞后续的 query 选中（串行时前一个抛错会导致选中逻辑不执行）
  await Promise.allSettled([reloadSceneTree(), reloadFolderLIst()]);

  await applyRouteSelectSceneId();

  // 初始化的时候，默认展开场景树
  handleSceneTreeExpand();
})

let lastHandledSelectSceneKey = '';
const applyRouteSelectSceneId = async () => {
  const raw = route.query.selectSceneId;
  const key = raw == null ? '' : String(raw);
  if (!key || key === lastHandledSelectSceneKey) return;
  const sceneId = Number(key);
  if (!Number.isFinite(sceneId) || sceneId <= 0) return;
  lastHandledSelectSceneKey = key;
  isExpandAll.value = true;
  expandedSceneKeys.value = collectSceneTreeKeys(treeData.value);
  await selectScene([sceneId], {node: findSceneNodeInTree(sceneTree.value, sceneId) || {id: sceneId, sceneType: 'SCENE'}});
};

onActivated(() => {
  applyRouteSelectSceneId();
});

// 调试期间刷新/关闭页面时给出浏览器原生拦截提示
const handleBeforeUnload = (e: BeforeUnloadEvent) => {
  if (isDebugging.value) {
    e.preventDefault();
    e.returnValue = '';
  }
};

watch(isDebugging, (val) => {
  if (val) {
    window.addEventListener('beforeunload', handleBeforeUnload);
  } else {
    window.removeEventListener('beforeunload', handleBeforeUnload);
  }
}, { immediate: true });

// 调试期间通过 Vue Router 跳转时给出原生 confirm 拦截
onBeforeRouteLeave(() => {
  if (isDebugging.value) {
    const confirmed = window.confirm(t('scene.debug.leaveConfirm'));
    if (confirmed) {
      exit();
    }
    return confirmed;
  }
});

// 场景列表拖拽
const onDrop = async ({
                        dragNode,
                        node: dropNode,
                        dropPosition
                      }: { dragNode: any, dropNode: any, dropPosition: number }) => {

  const data: any[] = treeData.value;

  // 检查是否允许拖拽：如果都是 SCENE 类型且要作为子节点，不允许
  if (dropPosition === 0 && dragNode.sceneType === 'SCENE' && dropNode.sceneType === 'SCENE') {
    console.warn('SCENE 类型的节点不能作为其他 SCENE 节点的子节点');
    return;
  }

  // 如果拖拽节点id是0 or null 就直接返回
  if (!dragNode.id || dragNode.id === 0) {
    message.warning(t('scene.tree.rootNoDrag'));
    return;
  }

  // **问题1: loop函数返回值类型声明错误**
  const loop = (
      data: any[],
      key: number,
      callback: (item: any, index: number, arr: any[]) => void
  ): boolean => {  // 这里需要返回boolean
    return data.some((item, index, arr) => {
      if (item.id === key) {
        callback(item, index, arr);
        return true;
      }
      if (item.children && item.children.length > 0) {
        return loop(item.children, key, callback);
      }
      return false;
    });
  };

  // 深拷贝拖拽节点，避免引用问题
  const dragNodeCopy = JSON.parse(JSON.stringify(dragNode));

  // 从原位置移除拖拽节点
  const removed = loop(data, dragNodeCopy.id, (_, index, arr) => {
    arr.splice(index, 1);
  });

  if (!removed) {
    console.error('未找到要拖拽的节点');
    return;
  }

  // **问题2: 需要先找到拖拽位置再执行操作**
  let inserted = false;

  // 根据拖拽位置插入到新位置
  if (dropPosition === 0) {
    // 作为子节点插入
    inserted = loop(data, dropNode.id, (item) => {
      // 检查目标节点是否允许有子节点
      if (item.sceneType !== 'FOLDER') {
        console.warn('只有 FOLDER 类型的节点才能有子节点');
        return;
      }

      item.children = item.children || [];

      // 更新拖拽节点的父节点ID
      dragNodeCopy.parentId = item.id;

      // 设置 sort 为子节点数量 + 1（从1开始）
      dragNodeCopy.sort = item.children.length + 1;
      item.children.push(dragNodeCopy);
    });
  } else {
    // 作为同级节点插入
    inserted = loop(data, dropNode.id, (_, index, arr) => {
      const insertIndex = dropPosition < 0 ? index : index + 1;

      // 更新拖拽节点的父节点ID
      // **问题3: 需要找到正确的parentId**
      // 如果是根节点的children，parentId应该是0
      dragNodeCopy.parentId = dropNode.parentId;

      // 插入节点
      arr.splice(insertIndex, 0, dragNodeCopy);

      // 重新排序所有节点，sort 从1开始递增
      arr.forEach((node, idx) => {
        node.sort = idx + 1;
      });
    });
  }

  if (!inserted) {
    console.error('插入节点失败');
    // 可以考虑恢复原状
    return;
  }


  // **问题4: 需要递归更新所有节点的sort**
  // 添加一个函数来递归更新整棵树的sort
  const updateTreeSorts = (nodes: any[], parentId: number | null = null) => {
    nodes.forEach((node, index) => {
      node.sort = index + 1;
      node.parentId = parentId;

      if (node.children && node.children.length > 0) {
        updateTreeSorts(node.children, node.id);
      }
    });
  };

  // 更新整棵树的sort
  if (data[0]?.children) {
    updateTreeSorts(data[0].children, 0); // 根节点的parentId为0
  }

  const result = await updateSort(data[0].children);
  if (result.data === true) {
    message.success(t('scene.common.updateSuccess'));
  } else {
    message.error({
      content: t('scene.common.updateFailed'),
      duration: 1
    })
  }
  await reloadSceneTree(projectStore.getProjectId);

  return;
};


const sceneStepList = ref<StepVO[]>([])

// 可勾选步骤 id（调试锁定中的步骤不可勾选），用于头部全选与已选计数
const selectableStepIds = computed<number[]>(() => {
  const ids: number[] = [];
  const walk = (nodes: any[]) => {
    (nodes || []).forEach((node: any) => {
      if (!isStepLocked(node.id)) ids.push(node.id);
      if (Array.isArray(node.children) && node.children.length) walk(node.children);
    });
  };
  walk(sceneStepList.value as any[]);
  return ids;
});

const isAllStepsChecked = computed(() =>
    selectableStepIds.value.length > 0
    && selectableStepIds.value.every((id) => checkedStepNode.value.includes(id)));

const isStepsIndeterminate = computed(() => {
  const total = selectableStepIds.value.length;
  if (total === 0) return false;
  const selected = selectableStepIds.value.filter((id) => checkedStepNode.value.includes(id)).length;
  return selected > 0 && selected < total;
});

const toggleSelectAllSteps = (e: any) => {
  checkedStepNode.value = e?.target?.checked ? [...selectableStepIds.value] : [];
};


// 搜索场景/目录的结果树（统一展示正式与派生场景，派生节点带「派生」标签区分）
const treeData = computed<any[]>(() => {
  let data = sceneTree.value;
  if (searchKey.value) {
    data = searchData(searchKey.value, data);
  }
  return data;
})

const buildNodeMenuItems = (node: any) => {
  if (node.sceneType === 'FOLDER') {
    return [
      {key: 'addSubFolder', label: t('scene.tree.newSubFolder')},
      {key: 'addSubScene', label: t('scene.tree.newScene')},
      ...(!isApiScene.value && hasSceneCreatePermission.value && node.id != null
          ? [{key: 'aiBrowserGenerate', label: 'AI 浏览器生成'}] : []),
      {key: 'editFolder', label: t('scene.tree.editFolder')},
      ...(node.id != null && node.id != 0
          ? [{key: 'deleteFolder', label: t('scene.tree.deleteFolder'), danger: true}]
          : []),
    ];
  }
  return [
    {key: 'editScene', label: t('scene.tree.editScene')},
    {key: 'deleteScene', label: t('scene.tree.deleteScene'), danger: true},
    ...(node.id != null && node.id != 0
        ? [{key: 'copyScene', label: t('scene.tree.copyScene')}]
        : []),
    ...(node.id != null && node.id != 0 && !isApiScene.value
        ? [{key: 'deriveScene', label: t('scene.derive.action')}]
        : []),
  ];
};

const handleNodeMenuClick = (node: any, {key}: { key: string }) => {
  switch (key) {
    case 'addSubFolder':
      userAddSubFolder(node.id);
      break;
    case 'addSubScene':
      userAddSubScene(node.id);
      break;
    case 'aiBrowserGenerate':
      openAiBrowserModalAtFolder(Number(node.id ?? 0));
      break;
    case 'editFolder':
      userAddOrUpdateFolder('编辑', node);
      break;
    case 'deleteFolder':
      handleFolderDelete(node.id);
      break;
    case 'editScene':
      userAddOrUpdateScene('编辑', node);
      break;
    case 'deleteScene':
      handleSceneDelete(node.id);
      break;
    case 'copyScene':
      handleSceneCopy(node.id);
      break;
    case 'deriveScene':
      openDeriveModal(node);
      break;
  }
};

const batchStepMenuItems = [
  {key: 'enable', label: t('scene.step.enable')},
  {key: 'disable', label: t('scene.step.disable')},
  {key: 'delete', label: t('qa.common.delete'), danger: true},
];

const handleBatchStepMenuClick = ({key}: { key: string }) => {
  if (key === 'enable') {
    batchEnabledStep();
  } else if (key === 'disable') {
    batchDisableStep();
  } else if (key === 'delete') {
    batchDeleteStep();
  }
};

// ==================== AI 派生场景 ====================
const deriveModalVisible = ref(false);
const deriveSourceScene = ref<Scene | null>(null);
const deriveSourceFolderName = ref('');

// 在场景树中按 id 查找节点名称（取源场景所属目录名，用于默认勾选元素库同名目录）
const findSceneNodeName = (id: any): string => {
  if (id == null) return '';
  const loop = (nodes: any[]): string => {
    for (const item of nodes || []) {
      if (String(item.id) === String(id)) return item.name || '';
      if (item.children?.length) {
        const found = loop(item.children);
        if (found) return found;
      }
    }
    return '';
  };
  return loop(sceneTree.value);
}

const openDeriveModal = (node: any) => {
  deriveSourceScene.value = node;
  deriveSourceFolderName.value = findSceneNodeName(node.parentId);
  deriveModalVisible.value = true;
}

// 派生场景保存成功：刷新场景树（统一树展示，派生节点带「派生」标签）
const onDerivedSaved = async () => {
  await reloadSceneTree();
  await reloadFolderLIst();
}

// ==================== AI 浏览器生成场景（复用自包含草稿工作台组件） ====================
const aiDraftWorkbenchRef = ref<InstanceType<typeof AiDraftWorkbench> | null>(null);
const aiDraftPanelActive = ref(false);

const openAiBrowserModal = async () => {
  const defaultPid = Number(currentEditFolder.value?.id || currentEditScene.value?.parentId || 0);
  aiDraftWorkbenchRef.value?.openNewTaskDialog(defaultPid);
};

const openAiBrowserModalAtFolder = async (folderId: number) => {
  aiDraftWorkbenchRef.value?.openNewTaskDialog(Number(folderId ?? 0));
};

const findSceneNodeInTree = (nodes: any[], id: number): any | null => {
  for (const n of nodes || []) {
    if (Number(n.id) === Number(id)) return n;
    const found = findSceneNodeInTree(n.children || [], id);
    if (found) return found;
  }
  return null;
};
const onAiBrowserSaved = async (payload: { sceneId: number }) => {
  await Promise.allSettled([reloadSceneTree(), reloadFolderLIst()]);
  const node = findSceneNodeInTree(sceneTree.value, Number(payload.sceneId));
  if (node) {
    await selectScene([node.id], {node});
  }
}

// 搜索的目录
const searchData = (keyword: any, sourceData?: any[]) => {
  const loop = (data: any) => {
    const result: any = [];
    data.forEach((item: any) => {
      if (item.name.indexOf(keyword) > -1) {
        result.push({...item});
      } else if (item.children) {
        const filterData = loop(item.children);
        if (filterData.length) {
          result.push({
            ...item,
            children: filterData
          })
        }
      }
    })
    return result;
  }
  return loop(sourceData || sceneTree.value);
}

// 当前是否全部展开
const isExpandAll = ref(true);
// 拖拽期间禁用节点 title tooltip，避免遮挡落点
const isDragging = ref(false);
// 控制每个节点 tooltip 的显隐，拖拽开始时强制全部隐藏
const tooltipVisibleMap = reactive<Record<string | number, boolean>>({});
watch(isDragging, (dragging) => {
  if (dragging) {
    Object.keys(tooltipVisibleMap).forEach((key) => {
      tooltipVisibleMap[key] = false;
    });
  }
});

// 场景树的展开
const handleSceneTreeExpand = () => {
  isExpandAll.value = !isExpandAll.value;
  expandedSceneKeys.value = !isExpandAll.value ? collectSceneTreeKeys(treeData.value) : [];
}

// 新建/编辑（目录）表单提交校验
const addFormRules = computed(() => ({
  parentId: [
    {
      required: true,
      message: t('scene.rules.parentFolder'),
    },
  ],
  name: [
    {
      required: true,
      message: t('scene.rules.folderName'),
    },
  ]
}));


// 编辑场景配置表单 提交检验规则
const updateSceneConfigFormRules = computed(() => ({
  'sceneBrowserConfig.browserType': [
    {
      required: true,
      message: t('scene.rules.browserType'),
    },
  ],
  'sceneBrowserConfig.runningType': [
    {
      required: true,
      message: t('scene.rules.runningType'),
    },
  ],
  'sceneBrowserConfig.windowMode': [
    {
      required: true,
      message: t('scene.rules.windowMode'),
    },
  ],
  'sceneBrowserConfig.windowSize': [
    {
      required: true,
      // antdv-next 要求自定义校验返回 Promise（async），不再支持 callback 风格
      validator: async (_rule: any, value: any) => {
        // 如果设置了跳过验证，则直接通过
        if (updateSceneConfigForm.value.sceneBrowserConfig?.windowMode === 'MAXIMIZE') {
          return;
        }
        // 否则检查是否为空
        if (!value || String(value).trim() === '') {
          throw new Error(t('scene.rules.windowSize'));
        }

        if (!/^(?!0)\d{1,4}x(?!0)\d{1,4}$/.test(value)) {
          throw new Error(t('scene.rules.windowSizeInvalid'));
        }
      }
    }
  ],
  'setting.timeout': [
    {
      required: true,
      message: t('scene.rules.timeout'),
    },
    {
      validator: async (_rule: any, value: any) => {
        if (value === undefined || value === null || value === '') {
          return;
        }
        const num = Number(value);
        if (Number.isNaN(num) || num < 0) {
          throw new Error(t('scene.rules.timeoutMin'));
        }
      }
    }
  ],
  'setting.preExecuteWaitingTime': [
    {
      required: true,
      message: t('scene.rules.preWait'),
    },
    {
      validator: async (_rule: any, value: any) => {
        if (value === undefined || value === null || value === '') {
          return;
        }
        const num = Number(value);
        if (Number.isNaN(num) || num < 0) {
          throw new Error(t('scene.rules.preWaitMin'));
        }
      }
    }
  ],
  'setting.waitingTimeAfterExecution': [
    {
      required: true,
      message: t('scene.rules.postWait'),
    },
    {
      validator: async (_rule: any, value: any) => {
        if (value === undefined || value === null || value === '') {
          return;
        }
        const num = Number(value);
        if (Number.isNaN(num) || num < 0) {
          throw new Error(t('scene.rules.postWaitMin'));
        }
      }
    }
  ],
  'setting.screenshotConfiguration': [
    {
      required: true,
      message: t('scene.rules.screenshot'),
    },
  ],
  'setting.errorHandlingStrategy': [
    {
      required: true,
      message: t('scene.rules.errorStrategy'),
    },
  ],
}));


// 新建/编辑(场景)表单提交校验
const addSceneFormRules = computed(() => ({
  parentId: [
    {
      required: true,
      message: t('scene.rules.parentFolder'),
    },
  ],
  name: [
    {
      required: true,
      message: t('scene.rules.sceneName'),
    },
  ],
  CrxData: [
    {
      required: true,
      message: t('scene.rules.crxData'),
    },
  ]

}));

// 导入场景表单校验
const importSceneFormRules = computed(() => ({
  parentId: (importSceneForm.value.mode === 'platform' && recordSaveMode.value === 'append')
      ? []
      : [
        {
          required: true,
          message: t('scene.rules.parentFolder'),
        },
      ],
  name: (importSceneForm.value.mode === 'mokatest-json'
      || (importSceneForm.value.mode === 'platform' && recordSaveMode.value === 'append'))
      ? []
      : [
        {
          required: true,
          message: t('scene.rules.sceneName'),
        },
      ],
  CrxData: importSceneForm.value.mode === 'playwright'
      ? [
        {
          required: true,
          message: t('scene.rules.crxData'),
        },
      ]
      : [],
}));

// Mokatest JSON 模式下解析到的场景数量
const importJsonSceneCount = computed(() => {
  if (!importJsonSceneData.value) return 0;
  return importJsonSceneData.value.scenes?.length || (importJsonSceneData.value.meta ? 1 : 0);
});

// 导入按钮是否可用
const canSubmitImport = computed(() => {
  const isRecordAppend = importSceneForm.value.mode === 'platform' && recordSaveMode.value === 'append';
  if (!isRecordAppend && importSceneForm.value.parentId == null) return false;
  if (importSceneForm.value.mode === 'mokatest-json') {
    return importJsonSceneCount.value > 0;
  }
  if (importSceneForm.value.mode === 'playwright') {
    return !!importSceneForm.value.CrxData?.trim();
  }
  if (importSceneForm.value.mode === 'platform') {
    if (recordSteps.value.length === 0) return false;
    return !isRecordAppend || recordAppendSceneId.value != null;
  }
  return false;
});

// 清空已上传的 JSON 文件
const clearImportJsonFile = () => {
  importJsonFileList.value = [];
  importJsonSceneData.value = null;
};

// 格式化文件大小
const formatFileSize = (size?: number): string => {
  if (size == null) return '';
  if (size < 1024) return `${size} B`;
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(2)} KB`;
  return `${(size / (1024 * 1024)).toFixed(2)} MB`;
};

// 取消新建/编辑 目录
const handleCancel = () => {
  folderFormVisible.value = false;
  addOrUpdateFolderFormRef.value.clearValidate();
  addOrUpdateFolderForm.value = {};
}

// 取消新建/编辑 场景
const handleSceneCancel = () => {
  sceneFormVisible.value = false;
  addOrUpdateSceneFormRef.value.clearValidate();
  addOrUpdateSceneForm.value = {};
}


// 添加/编辑 目录
const userAddOrUpdateFolder = (mode: string, folder: Scene | null) => {
  currentEditFolder.value = folder;
  modalMode.value = mode
  folderFormVisible.value = true;
  if (folder != null) {
    addOrUpdateFolderForm.value = folder;
  } else {
    addOrUpdateFolderForm.value.sceneType = 'FOLDER';
    addOrUpdateFolderForm.value.sceneCategory = props.sceneCategory;
  }
}

// 添加/编辑 场景
const userAddOrUpdateScene = (mode: string, scene: Scene | null = null) => {
  currentEditScene.value = scene;
  modalMode.value = mode
  sceneFormVisible.value = true;
  if (scene != null) {
    addOrUpdateSceneForm.value = scene;
  } else {
    addOrUpdateSceneForm.value.sceneType = 'SCENE';
    addOrUpdateSceneForm.value.sceneCategory = props.sceneCategory;
  }
}


// 添加子目录
const userAddSubFolder = (parentId: string) => {
  modalMode.value = '新建';
  folderFormVisible.value = true;
  addOrUpdateFolderForm.value.sceneType = 'FOLDER';
  addOrUpdateFolderForm.value.sceneCategory = props.sceneCategory;
  addOrUpdateFolderForm.value.parentId = parentId;
}

// 在目录下添加场景
const userAddSubScene = (parentId: string) => {
  modalMode.value = '新建';
  sceneFormVisible.value = true;
  addOrUpdateSceneForm.value.sceneType = 'SCENE';
  addOrUpdateSceneForm.value.sceneCategory = props.sceneCategory;
  addOrUpdateSceneForm.value.parentId = parentId;
}


// 确认添加目录
const handleFolderOk = async () => {
  if (await handleFolderBeforeOk() !== false) {
    folderFormVisible.value = false;
  }
};

const handleSceneOk = async () => {
  if (await handleSceneBeforeOk() !== false) {
    sceneFormVisible.value = false;
  }
};

const handleImportSceneOk = async () => {
  if (await handleImportSceneBeforeOk() === true) {
    importSceneVisible.value = false;
  }
};

const handleExportSceneOk = async () => {
  if (await handleExportSceneConfirm() === true) {
    exportSceneVisible.value = false;
  }
};

const handleSceneConfigOk = async () => {
  if (await handleSceneConfigBeforeOk() !== false) {
    sceneConfigFormVisible.value = false;
  }
};

const handleFolderBeforeOk = async () => {
  try {
    await addOrUpdateFolderFormRef.value?.validate();
  } catch (e) {
    return false;
  }

  let result;
  // 判断是否有id，如果有就是更新
  if (addOrUpdateFolderForm.value.id != null) {
    result = await updateScene(addOrUpdateFolderForm.value);
  } else {
    addOrUpdateFolderForm.value.projectId = projectStore.getProjectId;
    result = await addScene(addOrUpdateFolderForm.value);
  }

  if (result.data === true) {
    message.success({
      content: t('scene.modal.opSuccess', { mode: modalModeText.value }),
      duration: 1
    })
    // 清空表单
    addOrUpdateFolderForm.value = {};
    await reloadSceneTree();
    await reloadFolderLIst();
  } else {
    message.error({
      content: result.msg,
      duration: 1
    })
  }
  return true;
};


// 确认添加场景
const handleSceneBeforeOk = async () => {
  try {
    await addOrUpdateSceneFormRef.value?.validate();
  } catch (e) {
    return false;
  }

  let result;
  if (addOrUpdateSceneForm.value.id != null) {
    // id不为空代表是更新
    result = await updateScene(addOrUpdateSceneForm.value);
  } else { // 添加
    addOrUpdateSceneForm.value.projectId = projectStore.getProjectId;
    result = await addScene(addOrUpdateSceneForm.value);
  }
  if (result.data === true) {
    message.success({
      content: t('scene.modal.opSuccess', { mode: modalModeText.value }),
      duration: 1
    })
    // 重新加载目录
    await reloadSceneTree();
    await reloadFolderLIst();
    // 清空表单
    addOrUpdateSceneForm.value = {};

  } else {
    message.error({
      content: result.msg,
      duration: 1
    })
  }
  return true;
}


// 过滤之后的选择目录
const selectableTreeNode = computed(() => {
  if (modalMode.value == '新建') return folderList.value;
  if (!currentEditFolder.value) return folderList.value;
  return filterNodeAndSubNode(currentEditFolder.value.id);
});

// 过滤目录节点及其子节点
const filterNodeAndSubNode = (nodeId: string) => {
  const deepCloneAndFilter = (node: any): any | null => {
    // 如果是目标节点，返回null表示过滤掉
    if (node.id === nodeId) return null;

    // 创建新节点（深拷贝）
    const newNode = {...node};

    // 递归处理子节点
    if (node.children?.length) {
      const filteredChildren = node.children
          .map(deepCloneAndFilter)
          .filter((child: any) => child !== null);

      newNode.children = filteredChildren.length ? filteredChildren : undefined;
    }

    return newNode;
  };

  // 处理根节点是目标的情况
  if (folderList.value[0]?.id === nodeId) return [];

  // 处理普通情况
  const filteredRoot = deepCloneAndFilter(folderList.value[0]);
  return filteredRoot ? [filteredRoot] : [];
};


// 删除目录的确认框
const handleFolderDelete = async (deleteId: string) => {
  modal.confirm({
    title: t('qa.common.confirmDelete'),
    content: () => t('scene.modal.deleteFolderContent'),
    cancelText: t('qa.common.cancel'),
    okText: t('scene.common.ok'),
    onOk: async () => {
      await deleteFolderOrScene(deleteId);
    }
  });
};


// 删除场景的确认框
const handleSceneDelete = async (deleteId: string) => {
  modal.confirm({
    title: t('qa.common.confirmDelete'),
    content: () => t('scene.modal.deleteSceneContent'),
    cancelText: t('qa.common.cancel'),
    okText: t('scene.common.ok'),
    onOk: async () => {
      await deleteFolderOrScene(deleteId);
    }
  });
};


// 删除目录 or 场景
const deleteFolderOrScene = async (id: string) => {

  // 清空已选择节点的信息数据
  const clearSelectedSceneOrFolder = () => {
    currentEditFolder.value = treeData.value[0];
    currentEditScene.value = {};
    selectedScene.value = 0;
  }
  const result = await deleteScene(id);
  if (result.data === true) {
    message.success({
      content: t('scene.common.deleteSuccess'),
      duration: 1
    })
    clearSelectedSceneOrFolder();

    // 重新加载目录和场景
    await reloadSceneTree();
    await reloadFolderLIst();
    await reloadSelectedScene();

  } else {
    message.error({
      content: result.msg,
      duration: 1
    })
  }


}


// 场景信息备份
const topSceneInfo = ref<Scene>({});

// 选择场景
const selectScene = async (data: any, selectedNodes: any) => {
  aiDraftWorkbenchRef.value?.deactivateWorkspace();
  // 切换场景前，如果正在调试，提示用户终止调试
  if (isDebugging.value) {
    const confirmed = window.confirm(t('scene.debug.switchConfirm'));
    if (!confirmed) {
      return;
    }
    await exit();
  }
  selectedScene.value = data[0];
  if (selectedNodes.node != null && selectedNodes.node.sceneType === 'FOLDER') {
    currentEditFolder.value = selectedNodes.node;
    // 将当前步骤列表直接清空
    sceneStepList.value = [];
    // 将当前场景清空
    currentEditScene.value = {} as Scene;
    topSceneInfo.value = {} as Scene;
  } else if (selectedNodes.node != null && selectedNodes.node.sceneType === 'SCENE') {
    // 将当前文件清空
    currentEditFolder.value = {} as Scene;

    currentEditScene.value = selectedNodes.node;
    topSceneInfo.value = {...selectedNodes.node};
    // 获取步骤列表
    try {
      const result = await getStepList(currentEditScene.value.id);
      sceneStepList.value = result?.data || [];
    } catch (e) {
      console.error('获取步骤列表失败', e);
      sceneStepList.value = [];
    }
    // 加载环境列表并初始化环境选择
    await initSceneEnvironment();
  }
}

// 添加步骤
const addOperation = (config: any, schema: any, stepType: any) => {
  if (mutationsLocked.value) {
    message.warning(t('scene.debug.lockedAdd'));
    return;
  }
  stepFormVisible.value = true;
  currentOperationFormConfig.value = config;
  currentSchema.value = schema;
  currentStepDetail.value = {...createStep(stepType)};
}


// 添加相邻步骤
const addAdjacentStep = (step: TestStep, stepType: any, isChildren: boolean, source?: 'new' | 'import') => {
  if (mutationsLocked.value) {
    message.warning(t('scene.debug.lockedAdd'));
    return;
  }
  // API/SQL 步骤走「新建/引入」拆分入口
  if (stepType === 'api_request' || stepType === 'sql') {
    addApiStep(stepType === 'sql' ? SqlRequest : ApiRequest, null, stepType, source || 'new', {step, isChildren});
    return;
  }
  stepFormVisible.value = true;
  // 将stepType转为大写
  currentOperationFormConfig.value = getStepConfig(stepType.toUpperCase());
  currentStepDetail.value = {...createStep(stepType)};
  // 判断是否是添加子步骤
  if (isChildren) {
    // 如果是子步骤就得关联parentId
    currentStepDetail.value.parentId = step.id;
  } else {
    currentStepDetail.value.parentId = step.parentId;
  }
  // 改变标识
  isAdjacentStepAdd.value = true;
  adjacentTargetStepId.value = step.id;
  isAddChildStep.value = isChildren;
}

// 清空相邻步骤相关信息。重要：此方法保证 相邻步骤 取消保存之后，通过底部新增步骤时，不会触发相邻步骤的保存逻辑
const clearAdjacentStepInfo = () => {
  isAdjacentStepAdd.value = false;
  adjacentTargetStepId.value = '';
  isAddChildStep.value = false;
}


// ===== API/SQL 步骤：「新建 / 引入已有」入口拆分 =====
// 引入选择器
const apiSourcePickerVisible = ref(false);
const apiSourcePickerType = ref<'HTTP' | 'SQL'>('HTTP');
// 引入模式挂起的上下文：选定来源后继续打开步骤抽屉
const pendingApiStepContext = ref<{
  config: any;
  schema: any;
  stepType: any;
  adjacent?: { step: TestStep; isChildren: boolean };
} | null>(null);

// 将来源数据（新建模板 / 引入副本）注入步骤详情
const applyApiStepSource = (detail: any, sourceData: ApiStepSourceData) => {
  detail.apiRequestId = sourceData.apiRequestId;
  detail.apiName = sourceData.apiName;
  detail.apiConfig = sourceData.apiConfig;
  if (!detail.stepName || !String(detail.stepName).trim()) {
    detail.stepName = sourceData.apiName;
  }
};

// 打开 API/SQL 步骤抽屉（可携带来源数据；adjacent 存在时走相邻步骤新增语义）
const openApiStepDrawer = (config: any, schema: any, stepType: any, sourceData: ApiStepSourceData | null, adjacent?: {
  step: TestStep;
  isChildren: boolean
}) => {
  if (adjacent) {
    stepFormVisible.value = true;
    currentOperationFormConfig.value = getStepConfig(String(stepType).toUpperCase());
    currentStepDetail.value = {...createStep(stepType)};
    // 判断是否是添加子步骤
    if (adjacent.isChildren) {
      currentStepDetail.value.parentId = adjacent.step.id;
    } else {
      currentStepDetail.value.parentId = adjacent.step.parentId;
    }
    isAdjacentStepAdd.value = true;
    adjacentTargetStepId.value = adjacent.step.id;
    isAddChildStep.value = adjacent.isChildren;
  } else {
    stepFormVisible.value = true;
    currentOperationFormConfig.value = config;
    currentSchema.value = schema;
    currentStepDetail.value = {...createStep(stepType)};
  }
  if (sourceData) {
    applyApiStepSource(currentStepDetail.value, sourceData);
  }
};

// API/SQL 步骤入口：source='new' 带空白模板直接开抽屉；source='import' 先弹来源选择器
const addApiStep = (config: any, schema: any, stepType: any, source: 'new' | 'import', adjacent?: {
  step: TestStep;
  isChildren: boolean
}) => {
  if (mutationsLocked.value) {
    message.warning(t('scene.debug.lockedAdd'));
    return;
  }
  if (source === 'import') {
    apiSourcePickerType.value = stepType === 'sql' ? 'SQL' : 'HTTP';
    pendingApiStepContext.value = {config, schema, stepType, adjacent};
    apiSourcePickerVisible.value = true;
    return;
  }
  openApiStepDrawer(config, schema, stepType, stepType === 'sql' ? buildNewSqlStepData() : buildNewHttpStepData(), adjacent);
};

// 来源选择器确认：带着引入副本继续打开抽屉
const handleApiSourcePicked = (apiDetail: any) => {
  const ctx = pendingApiStepContext.value;
  pendingApiStepContext.value = null;
  if (!ctx) return;
  openApiStepDrawer(ctx.config, ctx.schema, ctx.stepType, buildImportedStepData(apiDetail), ctx.adjacent);
};


// 当前完整步骤信息
const currentStep = ref<TestStep>({} as TestStep);


// 添加/编辑步骤
const handleSubmit = async (stepDetail: any) => {
  // 调试锁定兜底：运行中禁止一切修改；暂停/失败挂起仅未执行步骤可保存
  if (mutationsLocked.value || isStepLocked(currentStep.value?.id)) {
    message.warning(t('scene.debug.lockedModify'));
    return;
  }

  let testStep = new TestStep();
  testStep.stepName = stepDetail.stepName;
  testStep.stepType = stepDetail.stepType;
  testStep.parentId = stepDetail.parentId != null && stepDetail.parentId !== ''
      ? Number(stepDetail.parentId)
      : 0;
  // 详情中剔除parentId（为什么剔除？因为拖拽的时候只会修改testStep的parentId，不会修改StepDetail大json里边的parentId,这就会导致，进行拖拽操作之后，在对步骤进行编辑保存，顺序就会出错）
  delete stepDetail.parentId;
  testStep.stepDetail = stepDetail;

  // 判断是否是新增
  if (currentStep.value.id != null) {
    // 有id就是更新
    testStep.id = currentStep.value.id;
    testStep.projectId = currentStep.value.projectId;
    testStep.scenarioId = currentStep.value.scenarioId;
    const result = await updateStep(testStep);
    if (result.data) {
      message.success({
        content: t('scene.common.updateSuccess'),
        duration: 1
      })
      // 重新加载步骤列表
      const result = await getStepList(currentEditScene.value.id);
      sceneStepList.value = result.data;

    }
  } else {
    // 没有id就是新增
    testStep.projectId = projectStore.getProjectId;
    testStep.scenarioId = currentEditScene.value.id != null ? String(currentEditScene.value.id) : '';

    // 判断是否为相邻步骤新增
    if (!isAdjacentStepAdd.value) {
      const result = await addStep(testStep);
      // 插入成功，重新加载步骤列表
      if (result.data) {
        message.success({
          content: t('scene.common.addSuccess'),
          duration: 1
        })
        // 重新加载步骤列表
        const result = await getStepList(currentEditScene.value.id);
        sceneStepList.value = result.data;
      }
    } else {
      const addAdjacentStepDTO = new AddAdjacentStepDTO();
      addAdjacentStepDTO.addStep = testStep;
      addAdjacentStepDTO.isChildren = isAddChildStep.value;
      addAdjacentStepDTO.targetStepId = adjacentTargetStepId.value;
      const result = await addAdjacentTestStep(addAdjacentStepDTO);
      // 插入成功，重新加载步骤列表
      if (result.data) {
        message.success({
          content: t('scene.common.addSuccess'),
          duration: 1
        })
        // 重新加载步骤列表
        const result = await getStepList(currentEditScene.value.id);
        sceneStepList.value = result.data;
        // 重置添加相邻步骤标识信息
        clearAdjacentStepInfo();
      }
    }

  }

}


// 顶部场景信息更新
const handleTopSceneNameEdit = (value: string) => {
  topSceneInfo.value.name = value;
  handleTopSceneInfoUpdate();
};

const handleTopSceneDescEdit = (value: string) => {
  topSceneInfo.value.description = value;
  handleTopSceneInfoUpdate();
};

const handleTopSceneInfoUpdate = async () => {
  // 就地编辑无 max-length 限制，保存前按原输入框口径截断
  topSceneInfo.value.name = topSceneInfo.value.name?.slice(0, 50);
  if (topSceneInfo.value.description) {
    topSceneInfo.value.description = topSceneInfo.value.description.slice(0, 200);
  }
  // 校验空信息
  if (topSceneInfo.value.name == null || topSceneInfo.value.name.trim() === '') {
    message.error({
      content: t('scene.message.sceneNameRequired'),
      duration: 1
    })
    // 重新赋值
    topSceneInfo.value = {...currentEditScene.value};
    return;
  }
  // 内容未变化（打开编辑态直接失焦）时不发请求，避免无效的成功提示和树刷新
  if (topSceneInfo.value.name === currentEditScene.value.name
      && (topSceneInfo.value.description || '') === (currentEditScene.value.description || '')) {
    return;
  }
  let result = await updateScene(topSceneInfo.value);
  if (result.data === true) {
    message.success({
      content: t('scene.modal.opSuccess', { mode: modalModeText.value }),
      duration: 1
    })
    // 重新加载目录
    await reloadSceneTree();
    await reloadFolderLIst();
    // 同步基准数据，供「内容未变化不保存」的守卫比对
    currentEditScene.value = {...currentEditScene.value, ...topSceneInfo.value};
    // 清空表单
    addOrUpdateSceneForm.value = {};

  } else {
    message.error({
      content: result.msg,
      duration: 1
    })
  }
  return true;

}


const ws = ref();

// API场景调试（WebSocket 实时推送）
const startApiDebug = async (command?: string) => {
  if (sceneStepList.value.length === 0) {
    message.warning({
      content: t('scene.debug.emptySteps'),
      duration: 1
    })
    return;
  }

  isDebugging.value = true;
  stepDebugList.value = [];

  // 重置 UI 场景挂起状态，防止状态串到 API 调试
  isPausedOnFailure.value = false;
  pausedFailureStepId.value = null;
  clearPauseTimer();

  // 默认整场景执行；可传入 from_/only_ 命令实现「从此处执行」「单步执行」
  const startCommand = command || ('start_' + currentEditScene.value.id);

  const apiBase = import.meta.env.VITE_API_BASE_URL || `${window.location.protocol}//${window.location.host}/`;
  const wsBase = apiBase.replace(/^http/, 'ws').replace(/\/$/, '');
  ws.value = new WebSocket(`${wsBase}/api/ws/apiSceneDebug`);

  ws.value.onopen = function () {
    ws.value.send(startCommand);
  };

    let pendingUpdate: any = null;
    let debounceTimer: any = null;

    ws.value.onmessage = function (event: any) {
      // 先解析消息形态：步骤结果是 JSON 对象；控制消息是 JSON 编码的纯字符串。
      // 失败步骤结果的 errorMessage 含「执行异常」字样，若先用 includes 判控制消息会把步骤结果误判为会话结束并丢弃
      let parsedMsg: any = null;
      try {
        parsedMsg = JSON.parse(event.data);
      } catch {
        parsedMsg = null;
      }
      const isStepResultMsg = parsedMsg !== null && typeof parsedMsg === 'object';
      const controlMsg = typeof parsedMsg === 'string'
          ? parsedMsg
          : (!parsedMsg && typeof event.data === 'string' ? event.data : '');

      // 处理文本消息（启动/结束通知）
      if (!isStepResultMsg && controlMsg) {
        if (controlMsg.includes('启动成功')) {
          return;
        }
        if (controlMsg.startsWith('启动失败')) {
          // 登录失效或无权限，触发一次 HTTP 登录检查（拦截器会自动跳转登录页）
          if (controlMsg.includes('未获取到登录信息') || controlMsg.includes('无权调试该场景')) {
            getUserInfo().catch(() => {});
          } else {
            message.error({ content: controlMsg, duration: 2 });
          }
          isDebugging.value = false;
          debugStatus.value = '未运行';
          return;
        }
        if (controlMsg.includes('执行结束') || controlMsg.includes('执行异常')) {
          // 先 flush 待处理的 debounce 更新
          if (debounceTimer) {
            clearTimeout(debounceTimer);
            debounceTimer = null;
          }
          if (pendingUpdate) {
            applyDebugUpdate(pendingUpdate);
            pendingUpdate = null;
          }
          const allSuccess = stepDebugList.value.every((s: any) =>
              s.result?.success === true || s.result?.status === 'SUCCESS' || s.result?.status === 'SKIPPED'
          );
          if (controlMsg.includes('执行异常')) {
            message.error({ content: controlMsg, duration: 2 });
          } else if (allSuccess) {
            message.success({ content: t('scene.debug.apiDebugPass'), duration: 2 });
          } else {
            message.error({ content: t('scene.debug.apiDebugFail'), duration: 2 });
          }
          isDebugging.value = false;
          debugStatus.value = '未运行';
          return;
        }
        // 未识别的字符串消息直接忽略
        return;
      }

      // 非 JSON 或空消息不处理
      if (!parsedMsg) return;

      const item = parsedMsg;
      // 递归映射后端结果为前端统一格式（含 childrenResults）
      const mapApiResult = (raw: any): any => ({
        step: { id: raw.stepId, stepName: raw.stepName, stepType: raw.stepType || 'API_REQUEST' },
        result: {
          success: raw.success,
          status: raw.status,
          errorMessage: raw.errorMessage,
          timeConsuming: raw.timeConsuming,
          response: raw.response,
          assertionResults: raw.assertionResults,
          extractedVariables: raw.extractedVariables
        },
        childrenResults: (raw.childrenResults || []).map(mapApiResult)
      });
      pendingUpdate = mapApiResult(item);

      if (debounceTimer) clearTimeout(debounceTimer);
      debounceTimer = setTimeout(() => {
        if (pendingUpdate) {
          applyDebugUpdate(pendingUpdate);
          pendingUpdate = null;
        }
      }, 50);
    };

    function applyDebugUpdate(mapped: any) {
      // 同一 stepId 已存在则替换（用于控制流步骤的增量更新），否则追加
      const existingIndex = stepDebugList.value.findIndex((s: any) => s.step?.id == mapped.step?.id);
      if (existingIndex >= 0) {
        const updated = [...stepDebugList.value];
        updated[existingIndex] = mapped;
        stepDebugList.value = updated;
      } else {
        stepDebugList.value = [...stepDebugList.value, mapped];
      }
    }

  ws.value.onerror = function (event: any) {
    // 连接异常，可能是登录失效，触发一次 HTTP 登录检查（拦截器会自动跳转登录页）
    getUserInfo().catch(() => {});
    message.error({
      content: t('scene.debug.apiConnError'),
      duration: 2
    });
    isDebugging.value = false;
    debugStatus.value = '未运行';
  };

  ws.value.onclose = function () {
    isDebugging.value = false;
    debugStatus.value = '未运行';
  };
}

// 从指定步骤开始执行（含该步骤到末尾）
const runApiSceneFromStep = (step: any) => {
  if (isDebugging.value) return;
  if (!step?.id || !currentEditScene.value?.id) return;
  message.info({ content: t('scene.debug.runFrom', { name: step.stepName }), duration: 1.5 });
  startApiDebug(`from_${currentEditScene.value.id}_${step.id}`);
}

// 仅执行单个步骤
const runApiSceneSingleStep = (step: any) => {
  if (isDebugging.value) return;
  if (!step?.id || !currentEditScene.value?.id) return;
  message.info({ content: t('scene.debug.runOnly', { name: step.stepName }), duration: 1.5 });
  startApiDebug(`only_${currentEditScene.value.id}_${step.id}`);
}

// 场景调试
// startCommand 可指定启动命令，如 start_<sceneId>_until_<stepId>（执行到指定步骤前自动暂停）
// ==================== AI 诊断/修复内嵌到步骤列表（无独立聚合抽屉入口） ====================
const aiInsightCards = ref<AiInsightCard[]>([]);
const aiNoticeShownThisRun = ref(false);
const aiBugModalOpen = ref(false);
const aiBugTargetCard = ref<AiInsightCard | null>(null);

const defaultBugEnvForBug = computed<'TEST' | 'STAGING' | 'PROD'>(() => {
  const env: any = envList.value.find((e: any) => e.id === selectedEnvironmentId.value);
  const label = String(env?.name || env?.envName || '').toLowerCase();
  if (/prod|生产/.test(label)) return 'PROD';
  if (/stag|预发|uat|灰度/.test(label)) return 'STAGING';
  return 'TEST';
});

watch(() => aiInsightCards.value.length, (count, prev) => {
  if (count > 0 && (prev || 0) === 0 && !aiNoticeShownThisRun.value) {
    aiNoticeShownThisRun.value = true;
    message.info({content: t('scene.inline.aiNotice'), duration: 3});
  }
});

const doInlineApply = async (card: AiInsightCard, scope: HealScope, andRetry: boolean, force = false): Promise<boolean> => {
  if (!card.suggestionId) return false;
  aiInsightCards.value = setCardApplying(aiInsightCards.value, card.suggestionId, true);
  try {
    await applyLocatorHeal(card.suggestionId, scope, force);
    aiInsightCards.value = markCardApplied(aiInsightCards.value, card.suggestionId, scope);
    message.success({
      content: scope === 'LIBRARY'
        ? t('scene.heal.libraryApplied', {name: card.elementName || '#' + card.elementId})
        : t('scene.heal.stepApplied', {name: card.stepName || '#' + card.stepId}),
      duration: 2.5,
    });
    await reloadSelectedScene();
    if (andRetry && isPausedOnFailure.value) {
      sendContinueRetry();
    }
    return true;
  } catch (e: any) {
    const errMsg = e?.msg || e?.response?.data?.msg || e?.response?.data?.message || e?.message || '';
    if (!force && errMsg.includes('干净回放验证未通过')) {
      modal.confirm({
        title: '补丁干净回放未通过',
        content: errMsg,
        okText: '仍强制落库',
        cancelText: t('scene.inline.debugCancel'),
        onOk: () => doInlineApply(card, scope, andRetry, true),
      });
      return false;
    }
    message.error({content: errMsg || t('scene.heal.stepApplyFail'), duration: 4});
    return false;
  } finally {
    aiInsightCards.value = setCardApplying(aiInsightCards.value, card.suggestionId, false);
  }
};

const handleInlineAdopt = async (payload: {card: AiInsightCard; scope: HealScope; andRetry: boolean}) => {
  const {card, andRetry} = payload;
  const scope: HealScope = card.patchKind === 'IFRAME' ? 'CURRENT_STEP' : payload.scope;
  if (!permission.hasPermission('auto:step:update')) {
    message.warning(t('scene.assist.noStepPerm'));
    return;
  }
  if (scope === 'LIBRARY') {
    if (!permission.hasPermission('auto:element:update')) {
      message.warning(t('scene.assist.noElementPerm'));
      return;
    }
    modal.confirm({
      title: t('scene.heal.libraryConfirmTitle'),
      content: t('scene.heal.libraryConfirmContent', {name: card.elementName || '#' + card.elementId}),
      okText: t('scene.heal.libraryConfirmOk'),
      cancelText: t('scene.heal.thinkAgain'),
      onOk: () => doInlineApply(card, scope, andRetry),
    });
    return;
  }
  await doInlineApply(card, scope, andRetry);
};

const handleInlineIgnore = (card: AiInsightCard) => {
  aiInsightCards.value = setCardIgnored(aiInsightCards.value, card.key, true);
};

const applySnapshotToCard = (suggestionId: string, resp: any) => {
  const payload = (resp && resp.data && resp.data.suggestionId) ? resp.data : resp;
  if (payload && payload.suggestionId === suggestionId) {
    aiInsightCards.value = applyPatchResult(aiInsightCards.value, payload);
  }
};

const handleInlineAdoptPatchItem = async (payload: {card: AiInsightCard; itemKey: string}) => {
  const sid = payload.card?.suggestionId;
  if (!sid || !payload.itemKey) return;
  if (!permission.hasPermission('auto:step:update')) {
    message.warning(t('scene.assist.noStepPerm'));
    return;
  }
  aiInsightCards.value = setCardApplying(aiInsightCards.value, sid, true);
  try {
    const resp: any = await applyLocatorHealItem(sid, payload.itemKey);
    applySnapshotToCard(sid, resp);
    message.success({content: t('scene.inline.stepItemAdoptOk'), duration: 2});
    await reloadSelectedScene();
  } catch (e: any) {
    const errMsg = e?.msg || e?.response?.data?.msg || e?.response?.data?.message || e?.message || '';
    message.error({content: errMsg || t('scene.heal.stepApplyFail'), duration: 4});
  } finally {
    aiInsightCards.value = setCardApplying(aiInsightCards.value, sid, false);
  }
};

const handleInlineDismissPatchItem = async (payload: {card: AiInsightCard; itemKey: string}) => {
  const sid = payload.card?.suggestionId;
  if (!sid || !payload.itemKey) return;
  if (!permission.hasPermission('auto:step:update')) {
    message.warning(t('scene.assist.noStepPerm'));
    return;
  }
  aiInsightCards.value = setCardApplying(aiInsightCards.value, sid, true);
  try {
    const resp: any = await dismissLocatorHealItem(sid, payload.itemKey);
    applySnapshotToCard(sid, resp);
  } catch (e: any) {
    const errMsg = e?.msg || e?.response?.data?.msg || e?.response?.data?.message || e?.message || '';
    message.error({content: errMsg || t('scene.heal.stepApplyFail'), duration: 4});
  } finally {
    aiInsightCards.value = setCardApplying(aiInsightCards.value, sid, false);
  }
};

const batchAdopting = ref(false);
const pendingFixProposalCount = computed(() =>
    aiInsightCards.value.filter(c => c.status === 'pending' && c.hasFixProposal && !!c.suggestionId).length);
const showAdoptAllButton = computed(() =>
    hasStepUpdatePermission.value && pendingFixProposalCount.value > 0);

const executeSequentialApply = async (targets: AiInsightCard[]): Promise<{ okCount: number; failCount: number }> => {
  let okCount = 0;
  let failCount = 0;
  for (const item of targets) {
    if (!item.suggestionId) continue;
    const sid = item.suggestionId;
    const scope: HealScope = item.patchKind === 'IFRAME' ? 'CURRENT_STEP' : item.scope;
    aiInsightCards.value = setCardApplying(aiInsightCards.value, sid, true);
    try {
      await applyLocatorHeal(sid, scope);
      aiInsightCards.value = markCardApplied(aiInsightCards.value, sid, scope);
      okCount++;
    } catch (e: any) {
      failCount++;
      const errMsg = e?.msg || e?.response?.data?.msg || e?.response?.data?.message || e?.message || '';
      console.warn('[AiHeal] 批量采纳单条失败 suggestionId=', sid, errMsg);
    } finally {
      aiInsightCards.value = setCardApplying(aiInsightCards.value, sid, false);
    }
  }
  return {okCount, failCount};
};

const runAdoptAll = async (targets: AiInsightCard[]) => {
  if (batchAdopting.value) return;
  batchAdopting.value = true;
  try {
    const {okCount, failCount} = await executeSequentialApply(targets);
    if (okCount > 0) {
      await reloadSelectedScene();
    }
    if (failCount === 0) {
      message.success({content: t('scene.inline.adoptAllSuccess', {count: okCount}), duration: 3});
    } else {
      message.warning({content: t('scene.inline.adoptAllPartial', {ok: okCount, fail: failCount}), duration: 4});
    }
  } finally {
    batchAdopting.value = false;
  }
};

const handleAdoptAll = () => {
  if (batchAdopting.value) return;
  if (!permission.hasPermission('auto:step:update')) {
    message.warning(t('scene.assist.noStepPerm'));
    return;
  }
  const targets = getAdoptablePendingCards(aiInsightCards.value);
  if (targets.length === 0) {
    message.info({content: t('scene.inline.batchNoneReady'), duration: 3});
    return;
  }
  const libCount = targets.filter(c => c.patchKind !== 'IFRAME' && c.scope === 'LIBRARY').length;
  modal.confirm({
    title: t('scene.inline.adoptAll'),
    content: t('scene.inline.adoptAllConfirm', {count: targets.length, libCount}),
    okText: t('scene.inline.adoptAll'),
    cancelText: t('scene.heal.thinkAgain'),
    onOk: () => runAdoptAll(targets),
  });
};

const handleInlineRollback = async (card: AiInsightCard) => {
  if (!card.suggestionId || card.applying) return;
  aiInsightCards.value = setCardApplying(aiInsightCards.value, card.suggestionId, true);
  try {
    await rollbackLocatorHeal(card.suggestionId);
    aiInsightCards.value = markCardRestored(aiInsightCards.value, card.suggestionId);
    message.success({content: t('scene.heal.rollbackOk'), duration: 2.5});
    await reloadSelectedScene();
  } catch (e: any) {
    const errMsg = e?.msg || e?.response?.data?.msg || e?.response?.data?.message || e?.message || '';
    message.error({content: errMsg || t('scene.heal.rollbackFail'), duration: 4});
  } finally {
    aiInsightCards.value = setCardApplying(aiInsightCards.value, card.suggestionId, false);
  }
};

const handleInlineOpenBug = (card: AiInsightCard) => {
  aiBugTargetCard.value = card;
  aiBugModalOpen.value = true;
};

const handleInlineBugCreated = (payload: {cardKey: string; bugId?: number | string}) => {
  aiInsightCards.value = markBugCreated(aiInsightCards.value, payload.cardKey, payload.bugId);
};

const handleInlineRetryStep = () => {
  if (isPausedOnFailure.value) sendContinueRetry();
};

const handleInlineScopeChange = (payload: {key: string; scope: HealScope}) => {
  aiInsightCards.value = setCardScope(aiInsightCards.value, payload.key, payload.scope);
};

const pendingDebugModalVisible = ref(false);
const pendingDebugApplying = ref(false);
const pendingDebugTargets = ref<AiInsightCard[]>([]);
let pendingDebugResolver: ((started: boolean) => void) | null = null;

const pendingDebugPatchCount = computed(() =>
    pendingDebugTargets.value.filter(c => c.patchKind === 'IFRAME').length);
const pendingDebugLibCount = computed(() =>
    pendingDebugTargets.value.filter(c => c.patchKind !== 'IFRAME' && c.scope === 'LIBRARY').length);

const settlePendingDebugModal = (started: boolean) => {
  pendingDebugModalVisible.value = false;
  const resolver = pendingDebugResolver;
  pendingDebugResolver = null;
  if (resolver) resolver(started);
};

const onPendingDebugModalCancel = () => {
  if (pendingDebugApplying.value) return;
  settlePendingDebugModal(false);
};

const startDebug = async (startCommand?: string): Promise<boolean> => {
  const pendingTargets = aiInsightCards.value.filter(
      c => c.status === 'pending' && c.hasFixProposal && !!c.suggestionId);
  if (isApiScene.value || pendingTargets.length === 0) {
    await executeStartDebug(startCommand);
    return true;
  }
  if (pendingDebugModalVisible.value) return false;
  pendingDebugTargets.value = pendingTargets.slice();
  pendingDebugCommand = startCommand;
  pendingDebugModalVisible.value = true;
  return new Promise<boolean>((resolve) => {
    pendingDebugResolver = resolve;
  });
};

const onUnadoptedDebugWithoutAdopt = async () => {
  if (pendingDebugApplying.value) return;
  pendingDebugModalVisible.value = false;
  const cmd = pendingDebugCommand;
  const resolver = pendingDebugResolver;
  pendingDebugResolver = null;
  await executeStartDebug(cmd);
  if (resolver) resolver(true);
};

let pendingDebugCommand: string | undefined;

const onUnadoptedAdoptAllAndDebug = async () => {
  if (pendingDebugApplying.value) return;
  if (!permission.hasPermission('auto:step:update')) {
    message.warning(t('scene.assist.noStepPerm'));
    return;
  }
  const targets = pendingDebugTargets.value.slice();
  pendingDebugApplying.value = true;
  try {
    const {okCount, failCount} = await executeSequentialApply(targets);
    if (failCount > 0) {
      message.error({content: t('scene.inline.adoptBeforeDebugFail', {ok: okCount, fail: failCount}), duration: 5});
      return;
    }
    const cmd = pendingDebugCommand;
    pendingDebugModalVisible.value = false;
    const resolver = pendingDebugResolver;
    pendingDebugResolver = null;
    await reloadSelectedScene();
    await executeStartDebug(cmd);
    if (resolver) resolver(true);
  } finally {
    pendingDebugApplying.value = false;
  }
};

const executeStartDebug = async (startCommand?: string) => {
  // 工作流视图有未保存节点时拦截
  if (stepListShowModel.value === 'workflow' && hasDirtyWorkflowNodes.value) {
    message.warning({
      content: t('scene.debug.workflowDirty'),
      duration: 2
    });
    return;
  }

  // 判断当前场景步骤是否为空
  if (sceneStepList.value.length === 0) {
    message.warning({
      content: t('scene.debug.emptySteps'),
      duration: 1
    })
    return;
  }

  // API场景走HTTP调试
  if (isApiScene.value) {
    return await startApiDebug();
  }

  // 清空上一次调试的 trace URL
  traceUrl.value = '';

  isDebugging.value = true;

  // 清空调试结果列表
  stepDebugList.value = [];

  // 清空上一轮调试遗留的内嵌 AI 建议
  aiInsightCards.value = [];
  aiNoticeShownThisRun.value = false;
  aiBugModalOpen.value = false;
  aiBugTargetCard.value = null;

  // 重置挂起重试状态，防止旧状态残留
  isPausedOnFailure.value = false;
  pausedFailureStepId.value = null;
  pausePending.value = false;
  clearPauseTimer();

  const apiBase = import.meta.env.VITE_API_BASE_URL || `${window.location.protocol}//${window.location.host}/`;
  const wsBase = apiBase.replace(/^http/, 'ws').replace(/\/$/, '');
  ws.value = new WebSocket(`${wsBase}/api/ws/debug`);

  ws.value.onopen = function () {
    ws.value.send(startCommand || ('start_' + currentEditScene.value.id));
    debugStatus.value = '运行中'
  };

  ws.value.onmessage = function (event: any) {
    // 先解析消息形态：步骤结果是 JSON 对象（含 step 字段）；控制消息是 JSON 编码的纯字符串。
    // 失败步骤结果的 errorMessage 含「执行异常/执行失败」字样，若先用 includes 判控制消息，
    // 会把该步骤结果误判为「会话结束」直接丢弃，导致失败挂起时失败步骤一直显示加载中
    let parsedMsg: any = null;
    try {
      parsedMsg = JSON.parse(event.data);
    } catch {
      parsedMsg = null;
    }
    const isStepResultMsg = parsedMsg && typeof parsedMsg === 'object' && parsedMsg.step;

    // ============ 控制消息（纯字符串） ============
    if (!isStepResultMsg) {
      // AI 定位修复方案 / 跨 iframe 补丁提案：合并进统一诊断卡片
      if (parsedMsg && parsedMsg.type === 'HEAL_SUGGESTED') {
        aiInsightCards.value = upsertHealSuggested(aiInsightCards.value, parsedMsg);
        return;
      }

      if (parsedMsg && parsedMsg.type === 'HEAL_PATCH_RESULT') {
        aiInsightCards.value = applyPatchResult(aiInsightCards.value, parsedMsg);
        return;
      }

      // AI 诊断结论（LOCATOR 及后续扩展类别）：并入按步骤聚合的统一卡片
      if (parsedMsg && parsedMsg.type === 'TRIAGE_RESULT') {
        aiInsightCards.value = upsertTriageResult(aiInsightCards.value, parsedMsg);
        return;
      }

      // 登录失效或无权限，触发一次 HTTP 登录检查（拦截器会自动跳转登录页）
      if (typeof event.data === 'string' && (event.data.includes('启动失败：未获取到登录信息') || event.data.includes('启动失败：无权调试该场景'))) {
        getUserInfo().catch(() => {});
        pausePending.value = false;
        isDebugging.value = false;
        debugStatus.value = '未运行';
        return;
      }

      // UI 场景调试手动暂停：进入倒计时等待用户点击继续调试
      if (typeof event.data === 'string' && event.data.includes('PAUSED:')) {
        const rawText = event.data.replace(/^"|"$/g, '');
        const parts = rawText.split(':');
        if (parts.length >= 2) {
          const deadlineMs = Number(parts[1]);
          console.log('[UI Debug] 收到 PAUSED, deadlineMs=', deadlineMs);
          pausePending.value = false;
          if (runUntilTargetId.value != null) {
            message.success({content: t('scene.debug.pausedAtTarget'), duration: 2});
            runUntilTargetId.value = null;
          }
          isDebugging.value = true;
          debugStatus.value = '暂停';
          // 手动暂停超时后直接终止调试
          startPauseCountdown(deadlineMs, sendTerminateDebug);
        }
        return;
      }

      // UI 场景调试失败挂起：进入倒计时等待用户点击继续重试
      if (typeof event.data === 'string' && event.data.includes('PAUSED_ON_FAILURE:')) {
        const rawText = event.data.replace(/^"|"$/g, '');
        const parts = rawText.split(':');
        if (parts.length >= 3) {
          const stepId = Number(parts[1]);
          const deadlineMs = Number(parts[2]);
          console.log('[UI Debug] 收到 PAUSED_ON_FAILURE, stepId=', stepId, 'deadlineMs=', deadlineMs);
          pausePending.value = false;
          isPausedOnFailure.value = true;
          pausedFailureStepId.value = stepId;
          isDebugging.value = true;
          debugStatus.value = '失败挂起';
          // 失败挂起超时后直接终止调试，不再自动重试
          startPauseCountdown(deadlineMs, sendTerminateDebug);
        }
        return;
      }

      // 重试失败（超时或步骤已变更）
      if (typeof event.data === 'string' && event.data.includes('RETRY_FAILED:')) {
        const rawText = event.data.replace(/^"|"$/g, '');
        message.error({ content: rawText, duration: 3 });
        clearPauseTimer();
        pausePending.value = false;
        isPausedOnFailure.value = false;
        pausedFailureStepId.value = null;
        isDebugging.value = false;
        debugStatus.value = '未运行';
        return;
      }

      // 暂停期间步骤发生变更，后端热加载并从锚点重跑：清空旧调试结果，等待新结果流入
      if (typeof event.data === 'string' && event.data.includes('STEPS_RELOADED')) {
        stepDebugList.value = [];
        message.info({ content: t('scene.debug.stepsReloaded'), duration: 3 });
        return;
      }

      // Trace 回放 URL：调试结束后后端推送 trace.zip 下载地址
      if (typeof event.data === 'string' && event.data.includes('TRACE:')) {
        const rawText = event.data.replace(/^"|"$/g, '');
        traceUrl.value = rawText.substring('TRACE:'.length);
        return;
      }

      // 执行结束或异常/失败：重置调试状态，避免按钮一直显示
      if (typeof event.data === 'string' && (event.data.includes('执行结束') || event.data.includes('执行异常') || event.data.includes('执行失败'))) {
        console.log('[UI Debug] 收到执行结束类消息:', event.data);
        pausePending.value = false;
        runUntilTargetId.value = null;
        isDebugging.value = false;
        debugStatus.value = '未运行';
        isPausedOnFailure.value = false;
        pausedFailureStepId.value = null;
        clearPauseTimer();
        return;
      }

      // 启动成功等系统消息及未识别字符串直接忽略
      return;
    }

    // ============ 步骤结果消息 ============
    const stepResult = parsedMsg;

    // 混合场景：API/SQL 步骤的响应 VO 后端放在 result.apiResponse，
    // 归一化到 result.response 供 ApiStepDebugResult/ApiDebugResult 直接渲染
    if ((stepResult?.step?.stepType === 'API_REQUEST' || stepResult?.step?.stepType === 'SQL')
        && stepResult?.result?.apiResponse
        && !stepResult.result.response) {
      stepResult.result.response = stepResult.result.apiResponse;
    }

    let updatedList = [...stepDebugList.value]; // 创建副本

    if (updatedList.length > 0) {
      const re = replaceOrPush(updatedList, stepResult);
      if (!re) {
        updatedList = [...updatedList, stepResult];
      }
    } else {
      updatedList = [stepResult];
    }
    // 赋值新数组，确保子组件能检测到变化
    stepDebugList.value = updatedList;

    function replaceOrPush(
        stepList: any[],
        newData: any
    ): boolean {
      // 1. 遍历当前列表进行查找
      for (let i = 0; i < stepList.length; i++) {
        const currentItem = stepList[i];
        // 检查当前项的ID是否匹配
        if (currentItem.step.id === newData.step.id) {
          // 简单替换 result 字段：
          stepList[i] = null;
          stepList[i] = newData;
          return true; // 替换成功，结束
        }
      }
      // 3. 遍历结束后，如果没有找到，则返回 false
      return false;
    }
  };


  ws.value.onerror = function (event: any) {
    // 连接异常，可能是登录失效，触发一次 HTTP 登录检查（拦截器会自动跳转登录页）
    getUserInfo().catch(() => {});
    pausePending.value = false;
    runUntilTargetId.value = null;
    isDebugging.value = false;
    debugStatus.value = '未运行';
    isPausedOnFailure.value = false;
    pausedFailureStepId.value = null;
    clearPauseTimer();

  };
  ws.value.onclose = function () {
    console.log('[UI Debug] WebSocket 关闭');
    pausePending.value = false;
    runUntilTargetId.value = null;
    isDebugging.value = false;
    debugStatus.value = '未运行';
    isPausedOnFailure.value = false;
    pausedFailureStepId.value = null;
    clearPauseTimer();
  };
}


const changeDebugStatus = async () => {
  // 失败挂起状态下点击主按钮，发送继续重试命令
  if (isPausedOnFailure.value) {
    return sendContinueRetry();
  }
  // API场景调试中，不支持暂停/继续
  if (isApiScene.value && isDebugging.value) {
    return;
  }
  if (!isDebugging.value && debugStatus.value === '未运行') {
    return await startDebug();
  }
  if (isDebugging.value && debugStatus.value === '运行中') {
    // 暂停请求已提交，等待当前步骤执行完成，避免重复发送
    if (pausePending.value) return;
    return await pause();
  }
  if (isDebugging.value && debugStatus.value === '暂停') {
    return await continu();
  }
}


const pause = async () => {
  if (ws.value != null) {
    ws.value.send('p');
    // 边界暂停：步骤执行完才生效，先提示等待，等后端 PAUSED 回执再切状态
    pausePending.value = true;
    message.info({content: t('scene.debug.pauseRequested'), duration: 2.5});
  }
}


const continu = async () => {
  if (ws.value != null) {
    ws.value.send('c');
    debugStatus.value = '运行中'
  }
}

// 执行到此步骤：未调试时从头执行并停在目标步骤前；暂停/失败挂起中继续执行到目标步骤前再停
const runUntilStep = async (step: any) => {
  if (!step?.id || !currentEditScene.value?.id) return;
  if (!isDebugging.value) {
    const started = await startDebug(`start_${currentEditScene.value.id}_until_${step.id}`);
    if (started) runUntilTargetId.value = step.id;
    return;
  }
  // 暂停/失败挂起中：发送 until 命令，继续执行到目标步骤前再次暂停
  if (ws.value != null && ws.value.readyState === WebSocket.OPEN) {
    ws.value.send(`until ${step.id}`);
    runUntilTargetId.value = step.id;
    isPausedOnFailure.value = false;
    pausedFailureStepId.value = null;
    clearPauseTimer();
    debugStatus.value = '运行中';
  }
}

const exit = async () => {
  if (ws.value != null) {
    const socket = ws.value;
    try {
      socket.send('q');
    } catch (e) {
      // WebSocket 状态异常时忽略，直接关闭连接
    }
    isDebugging.value = false;
    debugStatus.value = '未运行';
    clearPauseTimer();
    pausePending.value = false;
    runUntilTargetId.value = null;
    isPausedOnFailure.value = false;
    pausedFailureStepId.value = null;
    // 主动关闭连接，触发后端 afterConnectionClosed -> forceStop()，确保浏览器被关闭
    if (socket.readyState === WebSocket.OPEN || socket.readyState === WebSocket.CLOSING) {
      socket.close();
    }
  }
}


// 导入场景
const importScene = () => {
  importSceneVisible.value = true;
  importSceneForm.value = {
    mode: 'mokatest-json',
    name: '',
    parentId: 0,
    description: ''
  };
  importJsonFileList.value = [];
  importJsonSceneData.value = null;
  recordSteps.value = [];
  recordWarnings.value = [];
  recordSaveMode.value = 'new';
  recordAppendSceneId.value = null;
  syncElementsToLibrary.value = true;
  importElementParentId.value = -1;
  importBatchId.value = crypto.randomUUID();
  // 加载元素库目录（元素目标目录选择器数据源）
  getElementFolderList(String(projectStore.getProjectId ?? '')).then((res) => {
    elementFolderTree.value = sortElementFolderTree(res.data || []);
  });
  nextTick(() => {
    importSceneFormRef.value?.resetFields();
    recordImportPanelRef.value?.reset();
  });
}

// MokatestRecord 上传文件后步骤变化
const onRecordStepsChange = (steps: RecordStepDraft[], warnings?: string[], skipped?: Record<string, number>) => {
  recordSteps.value = steps;
  // 后端解析警告 + 跳过统计一起展示到步骤列表顶部
  const skippedItems = Object.entries(skipped || {})
      .map(([action, count]) => t('scene.record.skippedItem', {action, count}));
  recordWarnings.value = [...(warnings || []), ...skippedItems];
}

const handleImportSceneCancel = () => {
  importSceneVisible.value = false;
  importSceneForm.value = {
    mode: 'mokatest-json',
    name: '',
    parentId: 0,
    description: ''
  };
  importJsonFileList.value = [];
  importJsonSceneData.value = null;
  recordSteps.value = [];
  recordWarnings.value = [];
  recordSaveMode.value = 'new';
  recordAppendSceneId.value = null;
}

// Mokatest JSON 文件变更
const onImportJsonFileChange = (info: any) => {
  const fileList = info?.fileList || [];
  importJsonFileList.value = fileList;
  const fileItem = fileList?.[0];
  const rawFile = fileItem?.originFileObj || fileItem?.file;
  if (!fileItem || !rawFile) {
    importJsonSceneData.value = null;
    return;
  }
  const reader = new FileReader();
  reader.onload = (e) => {
    try {
      const json = JSON.parse(e.target?.result as string);
      importJsonSceneData.value = json;
      const scenes = json?.scenes || (json?.meta ? [json] : []);
      if (scenes.length > 0 && !importSceneForm.value.name) {
        importSceneForm.value.name = t('scene.import.batchName', { count: scenes.length });
      }
    } catch (err) {
      message.error(t('scene.import.jsonParseError'));
      importJsonSceneData.value = null;
    }
  };
  reader.readAsText(rawFile);
}

// 打开导出场景弹窗
const openExportSceneModal = () => {
  exportSceneVisible.value = true;
  exportSceneCheckedKeys.value = [];
  exportSceneSearchKey.value = '';
  // 默认展开所有目录，便于直接勾选
  exportSceneExpandedKeys.value = collectFolderIds(exportSceneTreeData.value);
}

// 确认导出场景
const handleExportSceneConfirm = async () => {
  const sceneIds = exportSceneCheckedKeys.value;
  if (!sceneIds || sceneIds.length === 0) {
    message.error(t('scene.export.selectOne'));
    return false;
  }
  const closeLoading = message.loading(t('scene.export.exporting'), 0);
  try {
    const result = await exportScenes(sceneIds);
    const data = result.data;
    const blob = new Blob([JSON.stringify(data, null, 2)], {type: 'application/json'});
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `scenes_${data?.scenes?.length || 0}_${Date.now()}.json`;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    URL.revokeObjectURL(url);
    message.success(t('scene.export.success'));
  } catch (err: any) {
    message.error(err?.response?.data?.msg || err?.message || t('scene.export.failed'));
    return false;
  } finally {
    closeLoading();
  }
  exportSceneVisible.value = false;
  exportSceneCheckedKeys.value = [];
  return true;
}

// 取消导出场景
const handleExportSceneCancel = () => {
  exportSceneVisible.value = false;
  exportSceneCheckedKeys.value = [];
}


// 确认导入场景
const handleImportSceneBeforeOk = async () => {
  try {
    await importSceneFormRef.value?.validate();
  } catch (e) {
    return false;
  }

  // CRX 数据导入
  if (importSceneForm.value.mode === 'playwright') {
    const stepInfo = importSceneForm.value.CrxData.split('\n')
        .filter((line: any) => line.trim()) // 过滤空行
        .map((line: any) => JSON.parse(line)); // 解析每行JSON
    const data = RecordUtilJsonFileParse.buildSceneInfoStepList(stepInfo);
    if (data.length <= 0) return false;

    const stepList = new Array();
    data.forEach((item: any) => {
      const testStep = new TestStep();
      testStep.stepName = item.stepName;
      testStep.stepType = item.stepType;
      testStep.description = item.description;
      testStep.orderIndex = item.orderIndex;
      testStep.parentId = item.parentId;
      testStep.stepDetail = item;
      testStep.projectId = projectStore.getProjectId;
      stepList.push(testStep);
    })
    const scenePayload: any = {
      name: importSceneForm.value.name,
      description: importSceneForm.value.description,
      parentId: importSceneForm.value.parentId,
      projectId: projectStore.getProjectId,
      importBatchId: importBatchId.value,
      syncElementsToLibrary: syncElementsToLibrary.value,
    };
    if (effectiveElementParentId.value !== undefined) {
      scenePayload.elementParentId = effectiveElementParentId.value;
    }
    let result = await importSceneInfo({
      scene: scenePayload,
      stepList: stepList
    });

    if (result.data === true) {
      message.success({
        content: t('scene.import.success'),
        duration: 1
      })
      // 重新加载目录
      await reloadSceneTree();
      await reloadFolderLIst();
    } else {
      message.error({
        content: result.msg,
        duration: 1
      })
    }
    handleImportSceneCancel();
    return true;
  }

  // Mokatest 场景 JSON 批量导入
  if (importSceneForm.value.mode === 'mokatest-json') {
    const scenes = importJsonSceneData.value?.scenes || (importJsonSceneData.value?.meta ? [importJsonSceneData.value] : []);
    if (!scenes || scenes.length === 0) {
      message.error(t('scene.import.uploadFirst'));
      return false;
    }
    try {
      const result = await importScenesJson({
        parentId: importSceneForm.value.parentId,
        projectId: String(projectStore.getProjectId),
        sceneCategory: props.sceneCategory,
        sceneDataList: scenes,
        syncElementsToLibrary: syncElementsToLibrary.value,
        elementParentId: effectiveElementParentId.value,
        importBatchId: importBatchId.value
      });
      if (result.data === true) {
        message.success({content: t('scene.import.importedCount', { count: scenes.length }), duration: 1});
        await reloadSceneTree();
        await reloadFolderLIst();
      } else {
        message.error({content: result.msg || t('scene.import.failed'), duration: 1});
      }
      handleImportSceneCancel();
      return true;
    } catch (err: any) {
      message.error(err?.response?.data?.msg || err?.message || t('scene.import.failed'));
      return false;
    }
  }

  // MokatestRecord 录制导入
  if (importSceneForm.value.mode !== 'platform') {
    return false;
  }
  if (recordSteps.value.length === 0) {
    message.error(t('scene.import.recordUploadFirst'));
    return false;
  }

  try {
    const isAppend = recordSaveMode.value === 'append';
    const result = await saveRecord({
      projectId: projectStore.getProjectId,
      name: isAppend ? undefined : importSceneForm.value.name,
      parentId: isAppend ? undefined : importSceneForm.value.parentId,
      description: importSceneForm.value.description,
      steps: recordSteps.value,
      sceneId: isAppend ? recordAppendSceneId.value ?? undefined : undefined,
      batchId: importBatchId.value,
      syncElementsToLibrary: syncElementsToLibrary.value,
      elementParentId: effectiveElementParentId.value
    });
    const sceneId = result.data;
    message.success({
      content: t('scene.common.saveSuccess'),
      duration: 1
    });
    await reloadSceneTree();
    await reloadFolderLIst();
    selectedScene.value = sceneId;
    await reloadSelectedScene();
    handleImportSceneCancel();
    return true;
  } catch (err: any) {
    message.error(err?.response?.data?.msg || err?.message || t('scene.common.saveFailed'));
    return false;
  }
}


// 确认提交场景配置
const handleSceneConfigBeforeOk = async () => {

  try {
    await updateSceneConfigFormRef.value?.validate();
  } catch (e) {
    message.error({
      content: t('scene.config.validateFailed'),
      duration: 1
    })
    return false;
  }

  // API场景：校验参数表和断言表
  if (isApiScene.value) {
    const refs = [
      { ref: sceneHeaderTableRef, label: t('scene.config.tabHeader') },
      { ref: sceneCookieTableRef, label: t('scene.config.tabCookie') },
      { ref: sceneVarTableRef, label: t('scene.config.tabVariable') },
    ];
    for (const item of refs) {
      if (item.ref.value?.validateAll) {
        const result = item.ref.value.validateAll();
        if (!result.valid) {
          message.error({ content: `${item.label}：${result.message}`, duration: 3 });
          return false;
        }
      }
    }
    if (sceneAssertTableRef.value?.validateAll) {
      const result = sceneAssertTableRef.value.validateAll();
      if (!result.valid) {
        message.error({ content: t('scene.config.assertError', { msg: result.message }), duration: 3 });
        return false;
      }
    }

    const headers = sceneHeaderTableRef.value?.getData?.() || [];
    const cookies = sceneCookieTableRef.value?.getData?.() || [];
    const variables = sceneVarTableRef.value?.getData?.() || [];
    const assertions = sceneAssertTableRef.value?.getData?.() || [];
    updateSceneConfigForm.value.apiSceneConfig = {
      sceneHeaders: headers,
      sceneCookies: cookies,
      sceneVariables: variables,
      sceneAssertions: assertions,
      environmentId: selectedEnvironmentId.value,
      environmentName: selectedEnvironmentName.value
    };
  }

  currentEditScene.value.sceneSetting = JSON.stringify(updateSceneConfigForm.value);

  const result = await updateSceneSetting(currentEditScene.value.id, JSON.stringify(updateSceneConfigForm.value));
  if (result.data === true) {
    message.success({
      content: t('scene.common.saveSuccess'),
      duration: 1
    })
  } else {
    message.error({
      content: t('scene.common.saveFailed'),
      duration: 1
    })

  }
}

const cancelDebugImage = (value: any) => {
  debugScreenShotDrawerVisible.value = value;
}

const editSceneConfig = async () => {
  if (currentEditScene.value.sceneSetting != null && currentEditScene.value.sceneSetting != '') {
    sceneConfigFormVisible.value = true;
    updateSceneConfigFormRef.value?.clearValidate();
    updateSceneConfigForm.value = JSON.parse(currentEditScene.value.sceneSetting);

    // API场景：加载场景级配置
    if (isApiScene.value) {
      nextTick(() => {
        if (updateSceneConfigForm.value.apiSceneConfig) {
          const cfg = updateSceneConfigForm.value.apiSceneConfig;
          if (sceneHeaderTableRef.value && cfg.sceneHeaders) {
            sceneHeaderTableRef.value.setData(cfg.sceneHeaders);
          }
          if (sceneCookieTableRef.value && cfg.sceneCookies) {
            sceneCookieTableRef.value.setData(cfg.sceneCookies);
          }
          if (sceneVarTableRef.value && cfg.sceneVariables) {
            sceneVarTableRef.value.setData(cfg.sceneVariables);
          }
          if (sceneAssertTableRef.value && cfg.sceneAssertions) {
            sceneAssertTableRef.value.setData(cfg.sceneAssertions);
          }
        } else {
          sceneConfigData.value = { sceneHeaders: [], sceneCookies: [], sceneVariables: [], sceneAssertions: [] };
          sceneHeaderTableRef.value?.setData?.([]);
          sceneCookieTableRef.value?.setData?.([]);
          sceneVarTableRef.value?.setData?.([]);
          sceneAssertTableRef.value?.setData?.([]);
        }
      });
    }
  }
}


// 复制场景
const handleSceneCopy = async (sceneId: number) => {
  let result = await cpoyScene(sceneId);
  if (result.data === true) {
    message.success({
      content: t('scene.common.copySuccess'),
      duration: 1
    })
    // 刷新列表
    await reloadSceneTree();
    await reloadFolderLIst();
  } else {
    message.error({
      content: result.msg,
      duration: 1
    })
  }

}

// 打开公共函数弹窗
const openCommonFunctionDialog = () => {
  commonFunctionVisible.value = true;
}

// API场景：环境选择变化
const onSceneEnvChange = (envId: number) => {
  if (!envId) {
    clearSceneEnv();
    return;
  }
  const selectedEnv = envList.value.find((e: any) => e.id === envId);
  if (selectedEnv) {
    currentSceneEnv.value = JSON.parse(JSON.stringify(selectedEnv));
    if (!sceneEnvConfig.value) {
      sceneEnvConfig.value = new RequestExecuteInfo();
    }
    sceneEnvConfig.value.envId = selectedEnv.id;
    sceneEnvConfig.value.envName = selectedEnv.envName;
    sceneEnvConfig.value.envCookies = selectedEnv.cookies
        ? JSON.parse(JSON.stringify(selectedEnv.cookies))
        : [];
    sceneEnvConfig.value.envHeaders = selectedEnv.headers
        ? JSON.parse(JSON.stringify(selectedEnv.headers))
        : [];
    // 如果有服务列表且未选择，默认选择第一个
    if (selectedEnv.serve && selectedEnv.serve.length > 0) {
      sceneEnvConfig.value.serve = JSON.parse(JSON.stringify(selectedEnv.serve[0]));
      sceneEnvConfig.value.baseUrl = selectedEnv.serve[0].address;
    } else {
      sceneEnvConfig.value.serve = undefined;
      sceneEnvConfig.value.baseUrl = undefined;
    }
  }
};

// API场景：服务地址选择变化
const onSceneServeChange = () => {
  if (currentSceneEnv.value.serve && sceneEnvConfig.value.serve) {
    const selectedServe = currentSceneEnv.value.serve.find(
        (s: any) => s.id === sceneEnvConfig.value.serve.id
    );
    if (selectedServe) {
      sceneEnvConfig.value.serve = JSON.parse(JSON.stringify(selectedServe));
      sceneEnvConfig.value.baseUrl = selectedServe.address;
    }
  }
};

// API场景：清空环境
const clearSceneEnv = () => {
  currentSceneEnv.value = {};
  sceneEnvConfig.value = new RequestExecuteInfo();
  sceneEnvVariablesText.value = '';
};

// API场景：解析环境变量文本
const parseSceneEnvVariables = () => {
  if (!sceneEnvVariablesText.value || !sceneEnvVariablesText.value.trim()) {
    sceneEnvConfig.value.envVariables = {};
    return;
  }
  try {
    const parsed = JSON.parse(sceneEnvVariablesText.value);
    if (typeof parsed === 'object' && parsed !== null) {
      sceneEnvConfig.value.envVariables = parsed;
    }
  } catch (e) {
    message.warning({content: t('scene.env.jsonInvalid'), duration: 2});
  }
};

// 加载环境列表
const loadEnvironmentList = async () => {
  if (!teamStore.teamId) return;
  try {
    const result = await getEnvList(Number(teamStore.teamId));
    envList.value = result?.data || [];
  } catch (e) {
    console.error('加载环境列表失败', e);
  }
};

// 环境配置弹窗：关闭后刷新下拉选项；当前选中的环境若在弹窗里被删除，清空选择避免挂着失效 environmentId
const envConfigVisible = ref(false);
watch(envConfigVisible, async (visible) => {
  if (visible) return;
  await loadEnvironmentList();
  if (selectedEnvironmentId.value
      && !envList.value.some((e: any) => e.id === selectedEnvironmentId.value)) {
    onEnvironmentChange(undefined as any);
  }
});

// 统计步骤树中引用了环境数据库连接的 SQL 步骤数（用于切换/清空环境时提示）
const countSqlEnvLinkedSteps = (steps: any[]): number => {
  let count = 0;
  const walk = (list: any[]) => {
    for (const s of list || []) {
      try {
        const detail = normalizeStepDetail(s.stepDetail);
        if (detail?.apiConfig?.sqlConfig?.dbConnectionName) count++;
      } catch { /* 忽略解析失败的步骤 */ }
      if (s.children?.length) walk(s.children);
    }
  };
  walk(steps);
  return count;
};

// 环境选择变化（API/UI 场景共用，自动保存到场景配置）
const onEnvironmentChange = async (envId: number) => {
  const prevEnvId = selectedEnvironmentId.value;
  await persistEnvironmentChange(envId);
  // 切换/清空环境后，提示引用了环境数据库连接的 SQL 步骤数，引导用户确认同名连接在新环境下存在
  if (prevEnvId !== selectedEnvironmentId.value) {
    const sqlCount = countSqlEnvLinkedSteps(sceneStepList.value);
    if (sqlCount > 0) {
      if (selectedEnvironmentId.value) {
        message.info({content: t('scene.env.sqlLinkedSwitch', { count: sqlCount }), duration: 3});
      } else {
        message.info({content: t('scene.env.sqlLinkedClear', { count: sqlCount }), duration: 3});
      }
    }
  }
};

// 保存环境选择到场景配置
const persistEnvironmentChange = async (envId: number | undefined) => {
  selectedEnvironmentId.value = envId || undefined;

  // 自动保存环境选择到场景配置
  if (currentEditScene.value?.id) {
    try {
      // 确保 updateSceneConfigForm 中有 apiSceneConfig
      let sceneSettingObj: any = {};
      if (currentEditScene.value.sceneSetting) {
        sceneSettingObj = JSON.parse(currentEditScene.value.sceneSetting);
      }
      if (!sceneSettingObj.apiSceneConfig) {
        sceneSettingObj.apiSceneConfig = {
          sceneHeaders: [],
          sceneCookies: [],
          sceneVariables: [],
          sceneAssertions: []
        };
      }
      sceneSettingObj.apiSceneConfig.environmentId = envId || undefined;
      sceneSettingObj.apiSceneConfig.environmentName = selectedEnvironmentName.value;

      const sceneSettingStr = JSON.stringify(sceneSettingObj);
      currentEditScene.value.sceneSetting = sceneSettingStr;
      await updateSceneSetting(currentEditScene.value.id, sceneSettingStr);
      message.success({ content: t('scene.env.updated'), duration: 1 });
    } catch (e) {
      console.error('自动保存环境配置失败', e);
      message.error({ content: t('scene.env.saveFailed'), duration: 2 });
    }
  }
};

// API场景：场景配置变化
const onSceneConfigChange = () => {
  // 数据通过ref组件的getData获取，保存时再收集
};

// 批量启用步骤
// 批量操作前过滤掉调试锁定的步骤（调试开始前勾选的步骤可能在调试中已执行，变为不可修改）
const filterUnlockedCheckedSteps = (): number[] => {
  const ids = checkedStepNode.value || [];
  const unlocked = ids.filter((id: number) => !isStepLocked(id));
  if (unlocked.length < ids.length) {
    message.warning(t('scene.step.skipLocked', { count: ids.length - unlocked.length }));
  }
  return unlocked;
}

const batchEnabledStep = async () => {
// 判断checkedKey是否为空
  if (checkedStepNode.value == null || checkedStepNode.value.length <= 0) {
    message.error({
      content: t('scene.step.selectFirst'),
      duration: 1
    })
    return;
  }
  const ids = filterUnlockedCheckedSteps();
  if (ids.length === 0) {
    message.error({content: t('scene.step.lockedInDebug'), duration: 1})
    return;
  }
  modal.confirm({
    title: t('scene.step.batchEnableTitle'),
    content: () => t('scene.step.batchEnableContent'),
    cancelText: t('qa.common.cancel'),
    okText: t('scene.common.ok'),
    onOk: async () => {
      const result = await batchEnable(ids);
      if (result.data) {
        message.success({
          content: t('scene.step.enableSuccess'),
          duration: 1
        })
        await reloadSelectedScene();
        // 清空所选节点
        checkedStepNode.value = [];
      }
    }
  })
}

// 批量禁用步骤
const batchDisableStep = async () => {
// 判断checkedKey是否为空
  if (checkedStepNode.value == null || checkedStepNode.value.length <= 0) {
    message.error({
      content: t('scene.step.selectFirst'),
      duration: 1
    })
    return;
  }
  const ids = filterUnlockedCheckedSteps();
  if (ids.length === 0) {
    message.error({content: t('scene.step.lockedInDebug'), duration: 1})
    return;
  }


  modal.confirm({
    title: t('scene.step.batchDisableTitle'),
    content: () => t('scene.step.batchDisableContent'),
    cancelText: t('qa.common.cancel'),
    okText: t('scene.common.ok'),
    onOk: async () => {
      const result = await batchDisable(ids);
      if (result.data) {
        message.success({
          content: t('scene.step.disableSuccess'),
          duration: 1
        })
        await reloadSelectedScene();
        // 清空所选节点
        checkedStepNode.value = [];
      }
    }
  })

}

// 批量删除步骤
const batchDeleteStep = async () => {
  // 判断checkedKey是否为空
  if (checkedStepNode.value == null || checkedStepNode.value.length <= 0) {
    message.error({
      content: t('scene.step.selectFirst'),
      duration: 1
    })
    return;
  }
  const ids = filterUnlockedCheckedSteps();
  if (ids.length === 0) {
    message.error({content: t('scene.step.lockedInDebug'), duration: 1})
    return;
  }


  modal.confirm({
    title: t('scene.step.batchDeleteTitle'),
    content: () => t('scene.step.batchDeleteContent'),
    cancelText: t('qa.common.cancel'),
    okText: t('scene.common.ok'),
    onOk: async () => {
      const result = await batchDelete(ids);
      if (result.data) {
        message.success({
          content: t('scene.common.deleteSuccess'),
          duration: 1
        })
        await reloadSelectedScene();
        // 清空所选节点
        checkedStepNode.value = [];
      }
    }
  })
}

// 导入已有步骤
const importExistStep = () => {
  importStepDialogVisible.value = true;
}


// ==================== 底部步骤操作栏（宽度自适应收纳） ====================

// 操作项定义：children 存在时渲染为下拉按钮
type FooterAction = {
  key: string;
  label: string;
  icon: string;
  type?: 'primary';
  style?: string;
  onClick?: () => void;
  children?: { label: string; onClick: () => void }[];
};

// 底部操作栏按钮清单（数据驱动，顺序即展示顺序）
const footerActions = computed<FooterAction[]>(() => {
  if (isApiScene.value) {
    return [
      {
        key: 'api_request', label: t('scene.action.httpRequest'), icon: 'icon-thunderbolt', type: 'primary',
        children: [
          {label: t('scene.action.newApi'), onClick: () => addApiStep(ApiRequest, null, 'api_request', 'new')},
          {label: t('scene.action.importApiCase'), onClick: () => addApiStep(ApiRequest, null, 'api_request', 'import')},
        ]
      },
      {
        key: 'sql', label: t('scene.action.sqlQuery'), icon: 'icon-storage', style: 'background-color:rgb(230, 245, 255)',
        children: [
          {label: t('scene.action.newSql'), onClick: () => addApiStep(SqlRequest, null, 'sql', 'new')},
          {label: t('scene.action.importSql'), onClick: () => addApiStep(SqlRequest, null, 'sql', 'import')},
        ]
      },
      {
        key: 'loop', label: t('scene.action.loop'), icon: 'icon-loop', style: 'background-color:rgb(230, 230, 255)',
        children: [
          {label: t('scene.action.forLoop'), onClick: () => addOperation(For, clickSchema, 'for')},
          {label: t('scene.action.whileLoop'), onClick: () => addOperation(While, null, 'while')},
        ]
      },
      {key: 'if', label: t('scene.action.if'), icon: 'icon-branch', style: 'background-color:rgb(230, 255, 240)', onClick: () => addOperation(IfAssert, ifSchema, 'if')},
      {key: 'script', label: t('scene.action.script'), icon: 'icon-code-sandbox', style: 'background-color:rgb(255, 240, 230)', onClick: () => addOperation(ScriptRequest, null, 'script')},
      {key: 'wait', label: t('scene.action.wait'), icon: 'icon-clock-circle', style: 'background-color:rgb(255, 255, 230)', onClick: () => addOperation(Wait, waitFixedDurationSchema, 'wait')},
    ];
  }
  return [
    {
      key: 'import', label: t('scene.action.importStep'), icon: 'icon-import', style: 'background-color:#ed4d8b',
      children: [
        {label: t('scene.action.importExistStep'), onClick: () => importExistStep()},
      ]
    },
    {
      key: 'api_request', label: t('scene.action.httpRequest'), icon: 'icon-thunderbolt', type: 'primary',
      children: [
        {label: t('scene.action.newApi'), onClick: () => addApiStep(ApiRequest, null, 'api_request', 'new')},
        {label: t('scene.action.importApiCase'), onClick: () => addApiStep(ApiRequest, null, 'api_request', 'import')},
      ]
    },
    {
      key: 'sql', label: t('scene.action.sqlQuery'), icon: 'icon-storage', style: 'background-color:rgb(230, 245, 255)',
      children: [
        {label: t('scene.action.newSql'), onClick: () => addApiStep(SqlRequest, null, 'sql', 'new')},
        {label: t('scene.action.importSql'), onClick: () => addApiStep(SqlRequest, null, 'sql', 'import')},
      ]
    },
    {
      key: 'browser', label: t('scene.action.browserOp'), icon: 'icon-compass', style: 'background-color:rgb(255, 230, 230)',
      children: [
        {label: t('scene.action.openPage'), onClick: () => addOperation(OpenPage, SCHEMA_REGISTRY['OPEN_PAGE'], 'open_page')},
        {label: t('scene.action.closePage'), onClick: () => addOperation(ClosePage, closePageSchema, 'close_page')},
        {label: t('scene.action.switchTab'), onClick: () => addOperation(SwitchTab, switchTabSchema, 'switch_tab')},
        {label: t('scene.action.forward'), onClick: () => addOperation(Forward, null, 'forward')},
        {label: t('scene.action.back'), onClick: () => addOperation(Back, null, 'back')},
        {label: t('scene.action.refresh'), onClick: () => addOperation(Refresh, null, 'refresh')},
      ]
    },
    {
      key: 'mouse', label: t('scene.action.mouseOp'), icon: 'icon-interaction', style: 'background-color:rgb(230, 255, 230)',
      children: [
        {label: t('scene.action.click'), onClick: () => addOperation(ClickForm, clickSchema, 'click')},
        {label: t('scene.action.hover'), onClick: () => addOperation(Hover, null, 'hover')},
        {label: t('scene.action.drag'), onClick: () => addOperation(Drag, null, 'drag')},
      ]
    },
    {
      key: 'loop', label: t('scene.action.loop'), icon: 'icon-loop', style: 'background-color:rgb(230, 230, 255)',
      children: [
        {label: t('scene.action.forLoop'), onClick: () => addOperation(For, clickSchema, 'for')},
        {label: t('scene.action.whileLoop'), onClick: () => addOperation(While, null, 'while')},
      ]
    },
    {key: 'wait', label: t('scene.action.wait'), icon: 'icon-clock-circle', style: 'background-color:rgb(255, 255, 230)', onClick: () => addOperation(Wait, waitFixedDurationSchema, 'wait')},
    {key: 'extract', label: t('scene.action.extract'), icon: 'icon-export', style: 'background-color:rgb(255, 230, 255)', onClick: () => addOperation(Extract, extractSchema, 'extract')},
    {key: 'keyboard', label: t('scene.action.keyboardOp'), icon: 'icon-command', style: 'background-color:rgb(230, 255, 255)', onClick: () => addOperation(Keyboard, keyboardInputSchema, 'keyboard')},
    {key: 'element_dom_operation', label: t('scene.action.elementDom'), icon: 'icon-code', style: 'background-color:rgb(235, 245, 255)', onClick: () => addOperation(ElementDomOperation, null, 'element_dom_operation')},
    {key: 'file_upload', label: t('scene.action.fileUpload'), icon: 'icon-upload', style: 'background-color:rgb(255, 245, 230)', onClick: () => addOperation(FileUpload, null, 'file_upload')},
    {key: 'assert', label: t('scene.action.assert'), icon: 'icon-check-circle', style: 'background-color:rgb(240, 230, 255)', onClick: () => addOperation(Assert, assertSchema, 'assert')},
    {key: 'if', label: t('scene.action.if'), icon: 'icon-branch', style: 'background-color:rgb(230, 255, 240)', onClick: () => addOperation(IfAssert, ifSchema, 'if')},
    {key: 'script', label: t('scene.action.script'), icon: 'icon-code-sandbox', style: 'background-color:rgb(255, 240, 230)', onClick: () => addOperation(ScriptRequest, null, 'script')},
    {key: 'iframe', label: t('scene.action.iframe'), icon: 'icon-layout', style: 'background-color:rgb(255, 230, 240)', onClick: () => addOperation(SwitchIframe, iframeSchema, 'iframe')},
    {key: 'dialog', label: t('scene.action.dialog'), icon: 'icon-message', style: 'background-color:rgb(255, 230, 240)', onClick: () => addOperation(Dialog, null, 'dialog')},
  ];
});

// 操作栏宽度自适应：展示不下的按钮收纳进「更多操作」
const FOOTER_BTN_GAP = 8;
const footerBarRef = ref<HTMLElement | null>(null);
const measureBarRef = ref<HTMLElement | null>(null);
const actionWidths = ref<number[]>([]);
const moreBtnWidth = ref(0);
// 默认全部展示，测量后再按实际宽度裁剪
const visibleActionCount = ref(Number.MAX_SAFE_INTEGER);

// 放不下的操作项
const overflowActions = computed<FooterAction[]>(() => {
  if (visibleActionCount.value >= footerActions.value.length) return [];
  return footerActions.value.slice(visibleActionCount.value);
});

const footerChildMenuItems = (action: FooterAction) =>
    (action.children || []).map((child) => ({key: child.label, label: child.label}));

const runFooterChildAction = (action: FooterAction, {key}: { key: string }) => {
  action.children?.find((child) => child.label === key)?.onClick?.();
};

const overflowMenuItems = computed(() => overflowActions.value.map((action) => ({
  key: action.key,
  label: action.label,
  children: action.children
      ? action.children.map((child) => ({key: `${action.key}:${child.label}`, label: child.label}))
      : undefined,
})));

const handleOverflowMenuClick = ({key}: { key: string }) => {
  const raw = String(key);
  const idx = raw.indexOf(':');
  if (idx < 0) {
    overflowActions.value.find((action) => action.key === raw)?.onClick?.();
    return;
  }
  const action = overflowActions.value.find((item) => item.key === raw.slice(0, idx));
  action?.children?.find((child) => child.label === raw.slice(idx + 1))?.onClick?.();
};

// 根据容器宽度和已测按钮宽度，计算能放得下多少个按钮
const updateVisibleActionCount = () => {
  const bar = footerBarRef.value;
  if (!bar || actionWidths.value.length === 0) return;
  const containerWidth = bar.clientWidth;
  if (containerWidth <= 0) return;
  const widths = actionWidths.value;
  let used = 0;
  let count = widths.length;
  for (let i = 0; i < widths.length; i++) {
    const itemWidth = widths[i] + FOOTER_BTN_GAP;
    // 不是最后一项时，需要为「更多操作」按钮预留位置；最后一项放得下就不需要预留
    const reserve = i === widths.length - 1 ? 0 : moreBtnWidth.value + FOOTER_BTN_GAP;
    if (used + itemWidth + reserve > containerWidth) {
      count = i;
      break;
    }
    used += itemWidth;
  }
  visibleActionCount.value = count;
}

// 通过隐藏测量区量出每个按钮和「更多操作」按钮的实际宽度
const measureFooterActions = async () => {
  await nextTick();
  const bar = measureBarRef.value;
  if (!bar) return;
  const items = Array.from(bar.querySelectorAll('.footer-measure-item')) as HTMLElement[];
  if (items.length === 0) return;
  const moreItem = bar.querySelector('.footer-measure-more') as HTMLElement | null;
  moreBtnWidth.value = moreItem ? moreItem.offsetWidth : 0;
  actionWidths.value = items
      .filter((el) => !el.classList.contains('footer-measure-more'))
      .map((el) => el.offsetWidth);
  updateVisibleActionCount();
}

// 监听操作栏容器尺寸变化，动态调整展示数量
let footerResizeObserver: ResizeObserver | null = null;

watch(() => footerBarRef.value, (el) => {
  if (footerResizeObserver) {
    footerResizeObserver.disconnect();
    footerResizeObserver = null;
  }
  if (el) {
    measureFooterActions();
    footerResizeObserver = new ResizeObserver(() => updateVisibleActionCount());
    footerResizeObserver.observe(el);
  }
}, {flush: 'post', immediate: true});

// API/UI 场景切换时按钮清单变化，需要重新量宽
watch(footerActions, () => {
  visibleActionCount.value = Number.MAX_SAFE_INTEGER;
  measureFooterActions();
});

onBeforeUnmount(() => {
  if (footerResizeObserver) {
    footerResizeObserver.disconnect();
    footerResizeObserver = null;
  }
});


watch(() => [currentEditScene.value, currentEditFolder.value], () => {
  // 仅做监听，不再自动清空调试列表
  // 切换场景的清空逻辑在 reloadSelectedScene 中处理
})


watch(
    () => projectStore.getProjectId,
    async (newProjectId, oldProjectId) => {
      if (newProjectId) {
        // 场景树与目录并行加载；切换项目后清空已选场景
        await Promise.allSettled([reloadSceneTree(), reloadFolderLIst()]);
        // 初始化的时候，默认展开场景树
        handleSceneTreeExpand();
        clearAllSelectSceneInfo();
      }
    }
    // 不在注册时立即执行：首次进入由 onMounted 统一加载，避免与 query 选中场景的执行链竞争导致选中被清空
);


</script>

<style scoped>

/* 导出场景弹窗：固定尺寸布局 */
.export-scene-dialog {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.export-scene-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
}

.export-scene-tree-wrapper {
  height: 380px;
  border: 1px solid #e5e6eb;
  border-radius: 4px;
  padding: 8px;
  box-sizing: border-box;
}

.export-scene-footer {
  color: #4e5969;
  font-size: 13px;
}

.export-scene-count {
  color: #1677ff;
  font-weight: 600;
}

/* 场景树节点：名称过长省略 + 悬浮显示全名（与 API 测试目录树一致） */
/* 让 Arco 树节点标题容器允许收缩，标题宽度自适应剩余空间，避免溢出产生横向滚动条。
   保留 min-width:0；不设置 overflow:hidden，否则拖拽落点指示线会被裁掉。
   给标题加 1px 上下外边距，使相邻节点的上下指示线重合，避免切换 target 时闪烁。 */
.tree-scroll-wrapper :deep(.ant-tree-node-content-wrapper) {
  min-width: 0;
  margin: 1px 0;
}

.tree-scroll-wrapper :deep(.ant-tree-title) {
  display: flex !important;
  align-items: center;
  flex: 1 !important;
  min-width: 0 !important;
}

.scene-node-title-wrap {
  position: relative;
  display: flex;
  align-items: center;
  flex: 1;
  max-width: 100%;
  min-width: 0;
  padding-right: 24px;
}

.scene-node-leaf-icon {
  position: absolute;
  right: calc(100% + 16px);
  top: 50%;
  transform: translateY(-50%);
  font-size: 16px;
  flex-shrink: 0;
}

.scene-node-title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 更多操作默认隐藏，悬浮时绝对定位到节点标题右侧 */
.tree-scroll-wrapper :deep(.ant-tree-treenode) .node-extra-actions {
  position: absolute;
  right: 4px;
  top: 50%;
  transform: translateY(-50%);
  visibility: hidden;
  z-index: 1;
}

.tree-scroll-wrapper :deep(.ant-tree-treenode:hover) .node-extra-actions {
  visibility: visible;
}

.node-extra-btn {
  padding: 0 4px;
}

.node-extra-icon {
  color: #1677ff;
  font-size: 12px;
}

.scene-page {
  padding: 0 20px 20px;
  display: flex;
  flex-direction: column;
  height: var(--page-container-height, calc(100vh - 60px));
}

.scene-main-row {
  display: flex;
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.scene-col {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.scene-side-col {
  flex-shrink: 0;
  transition: none;
}

.scene-card {
  display: flex;
  flex-direction: column;
  flex: 1;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  box-shadow: var(--ant-box-shadow-tertiary);
}

.scene-card :deep(.ant-card-body) {
  flex: 1;
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.scene-folder-card :deep(.ant-card-body) {
  padding: 16px 0;
}

.scene-tree-search-wrap {
  padding: 0 16px;
  margin-bottom: 8px;
}

.scene-node-derived-tag {
  flex: 0 0 auto;
  margin-left: 4px;
}

.scene-tree-search {
  width: 100%;
}

.scene-tree-actions {
  display: flex;
  width: 100%;
  padding: 0 16px;
  margin-bottom: 8px;
}

.tree-scroll-wrapper {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.tree-scroll-wrapper > div {
  overflow-x: hidden !important;
  overflow-y: auto !important;
  padding: 0 16px;
}

.tree-scroll-wrapper :deep(.ant-tree-treenode) {
  border-radius: 4px;
}

/* 左侧伸缩分隔条 */
.scene-main-resizer {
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

.scene-main-resizer.is-collapsed {
  width: 4px;
  cursor: col-resize;
  background: transparent;
  border-right: 1px solid #e5e6eb;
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
  background: #fff;
  border: 1px solid #e5e6eb;
  border-left: none;
  border-radius: 0 4px 4px 0;
  cursor: pointer;
  z-index: 10;
}

.sidebar-expand-btn:hover {
  background: #f2f3f5;
}

.sidebar-expand-icon {
  color: #1677ff;
  font-size: 14px;
}

.scene-main-resizer:hover .resizer-line,
.scene-main-resizer:active .resizer-line {
  background: #1677ff;
}

.resizer-line {
  width: 2px;
  height: 24px;
  border-radius: 1px;
  background: #e5e6eb;
}

.scene-right-col {
  display: flex;
  flex-direction: column;
  height: 100%;
  flex: 1;
  min-width: 0;
  box-shadow: var(--ant-box-shadow-tertiary);
}

.scene-right-col :deep(.ant-card-body) {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
  padding: 0;
}

.scene-empty {
  flex: 1;
  width: 100%;
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
}

.scene-empty-tip {
  color: #86909c;
  font-size: 13px;
}

.scene-top-card {
  flex: 0 0 auto;
  padding: 16px 16px 0;
}

/* 顶部栏：第一行身份+描述+调试主操作+环境/场景工具；分割线之下是列表/工作流切换 Tab；窄屏各自换行 */
.scene-top-bar {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.scene-top-main {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.scene-identity {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  flex: 1;
  min-width: 240px;
}

.scene-name-row {
  display: flex;
  align-items: center;
  gap: 10px;
  max-width: 100%;
}

/* 场景名即标题：typography 就地编辑，保持 17px/600 标题观感 */
.scene-name-text {
  margin-bottom: 0;
  font-size: 17px;
  font-weight: 600;
  color: #1d2129;
}

/* 描述：次级文字，空内容时显示占位文案 */
.scene-desc-text {
  margin-bottom: 0;
  font-size: 13px;
  color: #86909c;
}

.scene-category-tag {
  flex: 0 0 auto;
}

.scene-debug-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.debug-main-btn {
  min-width: 132px;
  white-space: nowrap;
}

.debug-main-btn :deep(.ant-typography) {
  color: inherit;
}

/* 视图切换 Tab 顶部分割线：负边距抵消卡片内边距（16px），通栏横贯 */
.scene-view-tabs-divider {
  margin: 8px -16px 0;
}

.scene-view-tabs {
  margin-top: 0;
}

/* 去掉 Tab 底部默认分割线（顶部已有通栏分割线） */
.scene-view-tabs :deep(.ant-tabs-nav::before) {
  display: none;
}

.scene-tools {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.scene-list-card,
.scene-flow-card,
.scene-workflow-card {
  flex: 1;
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.scene-list-card,
.scene-workflow-card {
  padding: 0 16px 16px;
  border-top: 1px solid var(--ant-color-border-secondary);
}

.scene-workflow-card {
  padding: 12px 16px 16px;
}

.scene-list-head {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: 48px;
  padding: 8px 0;
}

/* ===== API 场景主区域紧凑模式 ===== */
.scene-page.api-compact .scene-top-card {
  padding: 12px 16px 0;
}

.scene-page.api-compact .scene-view-tabs-divider {
  margin-top: 6px;
}

.scene-page.api-compact .scene-list-head {
  min-height: 40px;
  padding: 6px 0;
}

.scene-page.api-compact .scene-list-card {
  padding-bottom: 12px;
}

.scene-list-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ant-color-text-heading);
}

.scene-list-left {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.scene-selected-count {
  font-size: 12px;
  color: var(--ant-color-text-tertiary);
}

.scene-list-extra {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  flex-wrap: wrap;
}

.step-scroll-wrapper {
  flex: 1;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.step-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  scrollbar-width: thin;
  scrollbar-color: #c9cdd4 transparent;
}

.step-footer-card {
  flex: 0 0 auto;
  margin-top: 12px;
  padding: 12px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
}

/* 底部步骤操作栏：单行排列，放不下的收纳进「更多操作」 */
.footer-btn-bar {
  display: flex;
  align-items: center;
  flex-wrap: nowrap;
  gap: 8px;
  overflow: hidden;
}

/* 隐藏测量区：用于量出每个按钮的实际宽度，不可见不参与布局 */
.footer-measure-bar {
  position: absolute;
  height: 0;
  overflow: hidden;
  visibility: hidden;
  pointer-events: none;
  white-space: nowrap;
  display: flex;
  gap: 8px;
}

.ant-dropdown-open .anticon-down {
  transform: rotate(180deg);
}

.custom-light-green-border {
  border: 1px solid #a0d911;
}

.protocol-cards-container {
  display: flex;
  gap: 24px;
  padding: 60px;
  height: 100%;
  min-height: 70vh;
  align-items: center;
  justify-content: center;
  flex-wrap: wrap;
}

.protocol-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  width: 200px;
  height: 240px;
  background: #ffffff;
  border-radius: 12px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
  cursor: pointer;
  transition: all 0.3s ease;
  padding: 20px;
}

.protocol-card:hover {
  transform: translateY(-4px);
  border-color: #a855f7;
}

.icon-wrapper {
  width: 64px;
  height: 64px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 16px;
  transition: transform 0.3s ease;
}

.protocol-card:hover .icon-wrapper {
  transform: scale(1.1);
}

.icon {
  font-size: 24px;
}

.card-title {
  font-size: 14px;
  color: #4e5969;
  font-weight: 500;
  text-align: center;
  line-height: 1.5;
}


/* 导入场景弹窗：紧凑卡片数据源 + 全宽度表单，任何模式都不产生横向滚动 */
.import-source-radio-group {
  display: flex;
  gap: 12px;
  width: 100%;
  min-width: 0;
}

.import-source-radio-group :deep(.ant-radio-wrapper) {
  flex: 1 1 0;
  min-width: 0;
  margin-right: 0;
  padding: 0;
}

.import-source-radio-group :deep(.ant-radio-wrapper > span:last-child) {
  display: block;
  width: 100%;
  min-width: 0;
  padding: 0;
}

.import-source-radio-group :deep(.ant-radio) {
  display: none !important;
}

.import-source-card {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
  height: 100%;
  border: 1px solid #e5e6eb;
  border-radius: 8px;
  padding: 12px 10px;
  cursor: pointer;
  transition: border-color 0.2s, box-shadow 0.2s, background 0.2s;
  background: #fff;
  text-align: center;
  overflow: hidden;
}

.import-source-card:hover {
  border-color: #4080ff;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
}

.import-source-icon {
  font-size: 22px;
  color: #1677ff;
  margin-bottom: 6px;
}

.import-source-radio-group :deep(.ant-radio-wrapper-checked) .import-source-card {
  border-color: #1677ff;
  box-shadow: 0 0 0 2px rgba(22, 119, 255, 0.15);
}

.import-source-radio-group :deep(.ant-radio-wrapper-checked) .import-source-card::after {
  content: '✓';
  position: absolute;
  top: 0;
  right: 0;
  width: 22px;
  height: 22px;
  line-height: 22px;
  font-size: 12px;
  color: #fff;
  background: #1677ff;
  border-bottom-left-radius: 8px;
  border-top-right-radius: 7px;
}

.import-source-title {
  font-size: 14px;
  font-weight: 600;
  color: #1d2129;
  margin-bottom: 4px;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.import-source-desc {
  font-size: 12px;
  line-height: 1.5;
  color: #86909c;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 36px;
  max-width: 100%;
  word-break: break-word;
}

.import-config-row {
  margin-bottom: 8px;
}

/* 拖拽上传区 */
.import-drag-zone {
  width: 100%;
  box-sizing: border-box;
  min-height: 160px;
  border: 2px dashed #e5e6eb;
  border-radius: 8px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  background: #f7f8fa;
  transition: all 0.2s ease;
}

.import-drag-zone:hover {
  border-color: #1677ff;
  background: rgba(22, 119, 255, 0.04);
}

.import-drag-title {
  font-size: 14px;
  color: #1d2129;
  font-weight: 500;
  max-width: 100%;
  word-break: break-word;
}

.import-drag-desc {
  font-size: 12px;
  color: #86909c;
  max-width: 100%;
  word-break: break-word;
}

.import-file-card {
  width: 100%;
  box-sizing: border-box;
  min-height: 80px;
  border: 1px solid #e5e6eb;
  border-radius: 8px;
  padding: 16px 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  background: #fff;
  overflow: hidden;
}

.import-file-info {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 12px;
}

.import-file-info > div {
  flex: 1;
  min-width: 0;
}

.import-file-name {
  font-size: 14px;
  font-weight: 500;
  color: #1d2129;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.import-file-size {
  font-size: 12px;
  color: #86909c;
  margin-top: 2px;
}

.import-json-uploader,
.record-import-uploader {
  display: block;
  width: 100%;
  max-width: 100%;
}

.import-scene-form {
  min-width: 0;
  overflow-x: hidden;
  box-sizing: border-box;
  padding: 0 2px;
}

.import-scene-form :deep(.ant-row) {
  min-width: 0;
}

.import-scene-form :deep(.ant-col) {
  min-width: 0;
}

.import-scene-form :deep(.ant-form-item) {
  margin-bottom: 12px;
}

.import-scene-form :deep(.ant-form-item-label) {
  line-height: 22px;
  padding-bottom: 4px;
}

.import-scene-form :deep(.ant-form-item-control),
.import-scene-form :deep(.ant-form-item-control-input),
.import-scene-form :deep(.ant-form-item-control-input-content) {
  min-width: 0;
  max-width: 100%;
}

.import-scene-form :deep(.ant-upload-wrapper),
.import-scene-form :deep(.ant-upload),
.import-scene-form :deep(.ant-upload-select),
.import-scene-form :deep(.ant-upload-drag) {
  display: block;
  width: 100%;
  max-width: 100%;
}

.import-scene-form :deep(.ant-upload-drag-container) {
  display: block;
  width: 100%;
}

.import-scene-form :deep(textarea) {
  max-width: 100%;
  word-break: break-word;
}

.import-scene-form :deep(.ant-alert) {
  width: 100%;
  min-width: 0;
  align-items: flex-start;
}

.import-scene-form :deep(.ant-alert-content) {
  min-width: 0;
  flex: 1;
}

.import-scene-form :deep(.ant-alert-message) {
  white-space: normal;
  word-break: break-word;
  overflow-wrap: anywhere;
}

/* MokatestRecord 模式：上传区紧凑单列，左右两列底边对齐 */
.record-import-left,
.record-import-right {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.record-import-uploader :deep(.record-upload-area) {
  flex-direction: column;
  padding: 14px 12px;
  gap: 4px;
}

.record-import-uploader :deep(.record-upload-area div) {
  margin-top: 0 !important;
}

.record-import-uploader :deep(.record-upload-area div:first-of-type) {
  font-size: 13px;
}

.record-import-uploader :deep(.record-upload-area div:last-of-type) {
  font-size: 12px;
  color: var(--color-text-3);
  word-break: break-word;
}

.record-import-right :deep(.record-step-list-card) {
  margin-bottom: 12px;
  min-width: 0;
  width: 100%;
}

.suggest-list {
  border: 1px solid #f0f0f0;
  border-radius: 8px;
  padding: 4px 12px;
}

.suggest-item {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 10px 0;
  border-bottom: 1px solid #f0f0f0;
}

.suggest-item:last-child {
  border-bottom: none;
}

.suggest-actions {
  flex-shrink: 0;
  display: flex;
  align-items: center;
}
</style>