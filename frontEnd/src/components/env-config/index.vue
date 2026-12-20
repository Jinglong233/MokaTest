<template>
  <component :is="wrapperComponent" v-bind="wrapperProps">
    <div class="env-manager-layout">
      <!-- 左侧菜单 -->
      <div class="left-menu">
        <div class="menu-header">
          <span class="title">{{ $t('components.envConfig.globalSection') }}</span>
        </div>

        <!-- 全局配置项 -->
        <div
          class="menu-item"
          :class="{
            active: selectedType === 'global' && selectedKey === 'params',
          }"
          @click="selectGlobalItem('params')"
        >
          <icon-settings class="menu-icon" />
          <span>{{ $t('components.envConfig.globalParams') }}</span>
        </div>
        <div
          class="menu-item"
          :class="{
            active: selectedType === 'global' && selectedKey === 'script',
          }"
          @click="selectGlobalItem('script')"
        >
          <icon-file class="menu-icon" />
          <span>{{ $t('components.envConfig.globalScript') }}</span>
        </div>

        <div class="menu-divider"></div>

        <!-- 环境列表 -->
        <div class="menu-header">
          <span class="title">{{ $t('components.envConfig.envSection') }}</span>
          <Button type="text" size="small" @click="openNewEnvModal">
            <template #icon>
              <icon-plus />
            </template>
          </Button>
        </div>

        <div class="env-list">
          <div
            v-for="env in envList"
            :key="env.id"
            class="menu-item env-item"
            :class="{
              active: selectedType === 'env' && selectedEnvId === env.id,
            }"
            @click="selectEnv(env.id)"
          >
            <icon-folder class="menu-icon" />
            <span class="env-name">{{ env.envName }}</span>
            <Dropdown
              v-if="hasAnyEnvPermission"
              :trigger="['click']"
              :menu="{ items: buildEnvMenuItems() }"
              @menu-click="(info) => handleEnvMenuClick(String(info.key), env)"
            >
              <div class="env-actions" @click.stop>
                <icon-more />
              </div>
            </Dropdown>
          </div>
        </div>

        <Button
          type="dashed"
          block
          size="small"
          @click="openNewEnvModal"
          class="add-env-btn"
        >
          <template #icon>
            <icon-plus />
          </template>
          {{ $t('components.envConfig.newEnv') }}
        </Button>
      </div>

      <!-- 右侧内容区 -->
      <div class="right-content">
        <!-- 全局参数（带 Tab） -->
        <div
          v-if="selectedType === 'global' && selectedKey === 'params'"
          class="content-panel"
        >
          <div class="panel-header">
            <span class="title">{{ $t('components.envConfig.globalParams') }}</span>
          </div>
          <div class="panel-body">
            <Tabs v-model:active-key="globalParamsActiveTab" type="line">
              <TabPane :key="GlobalRequestVarType.COOKIE">
                <template #tab><Badge :show-zero="true" :count="globalCookies.length" :styles="{ indicator: tabBadgeStyle }" :offset="[8, 0]">{{ $t('components.envConfig.globalCookie') }}</Badge></template>
                <div class="tab-description">
                  {{ $t('components.envConfig.globalCookieDesc') }}
                </div>
                <GlobalParameterTable
                  ref="globalCookieTableRef"
                  :type="GlobalRequestVarType.COOKIE"
                  :team-id="props.teamId"
                  :data="globalCookies"
                  :disabled="!hasGlobalVarUpdatePermission"
                  @add="handleGlobalVarAdd"
                  @update="handleGlobalVarUpdate"
                  @delete="handleGlobalVarDelete"
                />
              </TabPane>
              <TabPane :key="GlobalRequestVarType.HEADER">
                <template #tab><Badge :show-zero="true" :count="globalHeaders.length" :styles="{ indicator: tabBadgeStyle }" :offset="[8, 0]">{{ $t('components.envConfig.globalHeader') }}</Badge></template>
                <GlobalParameterTable
                  ref="globalHeaderTableRef"
                  :type="GlobalRequestVarType.HEADER"
                  :team-id="props.teamId"
                  :data="globalHeaders"
                  :disabled="!hasGlobalVarUpdatePermission"
                  @add="handleGlobalVarAdd"
                  @update="handleGlobalVarUpdate"
                  @delete="handleGlobalVarDelete"
                />
              </TabPane>
              <TabPane :key="GlobalRequestVarType.VARIABLE">
                <template #tab><Badge :show-zero="true" :count="globalVariables.length" :styles="{ indicator: tabBadgeStyle }" :offset="[8, 0]">{{ $t('components.envConfig.globalVariable') }}</Badge></template>
                <GlobalParameterTable
                  ref="globalVariableTableRef"
                  :type="GlobalRequestVarType.VARIABLE"
                  :team-id="props.teamId"
                  :data="globalVariables"
                  :disabled="!hasGlobalVarUpdatePermission"
                  @add="handleGlobalVarAdd"
                  @update="handleGlobalVarUpdate"
                  @delete="handleGlobalVarDelete"
                />
              </TabPane>
              <TabPane :key="GlobalRequestVarType.ASSERT">
                <template #tab><Badge :show-zero="true" :count="globalAsserts.length" :styles="{ indicator: tabBadgeStyle }" :offset="[8, 0]">{{ $t('components.envConfig.globalAssert') }}</Badge></template>
                <div class="tab-description">
                  {{ $t('components.envConfig.globalAssertDesc') }}
                </div>
                <Table
                  :columns="assertColumns"
                  :data-source="globalAsserts"
                  bordered
                  :pagination="false"
                >
                  <template #bodyCell="{ column, record, index }">
                    <template v-if="column.key === 'status'">
                      <Switch
                        size="small"
                        v-model:checked="record.disabled"
                        :checked-value="false"
                        :un-checked-value="true"
                        :disabled="!hasGlobalVarUpdatePermission"
                        @change="() => handleAssertStatusChange(record)"
                      />
                    </template>
                    <template v-else-if="column.key === 'name'">
                      <span>{{ record.name }}</span>
                    </template>
                    <template v-else-if="column.key === 'rule'">
                      <span class="assert-summary">{{ getAssertSummary(record) }}</span>
                    </template>
                    <template v-else-if="column.key === 'operation'">
                      <Space>
                        <Button :disabled="!hasGlobalVarUpdatePermission" type="text" size="small" @click="openEditAssertModal(index)">
                          <template #icon>
                            <icon-edit />
                          </template>
                        </Button>
                        <Button :disabled="!hasGlobalVarUpdatePermission" type="text" danger size="small" @click="handleAssertDelete(index)">
                          <template #icon>
                            <icon-delete />
                          </template>
                        </Button>
                      </Space>
                    </template>
                  </template>
                </Table>
                <Button :disabled="!hasGlobalVarUpdatePermission" type="dashed" block size="small" @click="openAddAssertModal" class="add-btn">
                  <template #icon>
                    <icon-plus />
                  </template>
                  {{ $t('components.envConfig.addGlobalAssert') }}
                </Button>
              </TabPane>
            </Tabs>
          </div>
        </div>

        <!-- 全局脚本 -->
        <div
          v-if="selectedType === 'global' && selectedKey === 'script'"
          class="content-panel"
        >
          <div class="panel-header">
            <span class="title">{{ $t('components.envConfig.globalScript') }}</span>
          </div>
          <div class="panel-body">
            <Tabs v-model:active-key="globalScriptActiveTab" type="line">
              <TabPane key="pre" :tab="$t('components.envConfig.preScript')">
                <TextArea
                  v-model:value="globalPreScript"
                  :placeholder="$t('components.envConfig.preScriptPlaceholder')"
                  :auto-size="{ minRows: 15, maxRows: 20 }"
                  :disabled="!hasGlobalVarUpdatePermission"
                  @blur="saveGlobalScript"
                />
              </TabPane>
              <TabPane key="post" :tab="$t('components.envConfig.postScript')">
                <TextArea
                  v-model:value="globalPostScript"
                  :placeholder="$t('components.envConfig.postScriptPlaceholder')"
                  :auto-size="{ minRows: 15, maxRows: 20 }"
                  :disabled="!hasGlobalVarUpdatePermission"
                  @blur="saveGlobalScript"
                />
              </TabPane>
            </Tabs>
          </div>
        </div>

        <!-- 环境详情 -->
        <div v-if="selectedType === 'env'" class="content-panel">
          <div class="panel-header">
            <Space>
              <span class="title">{{ $t('components.envConfig.envName') }}</span>
              <Input
                v-if="currentEnvData"
                aria-label="1"
                v-model:value="currentEnvData.envName"
                :disabled="!hasEnvUpdatePermission"
                @blur="saveCurrentEnvironment"
              />
            </Space>
          </div>
          <div class="panel-body env-detail">
            <Tabs v-model:active-key="envActiveTab" type="line">
              <TabPane key="envVar">
                <template #tab><Badge :show-zero="true" :count="envVarCount" :styles="{ indicator: tabBadgeStyle }" :offset="[8, 0]">{{ $t('components.envConfig.envVar') }}</Badge></template>
                <EnvironmentParameterTable
                  ref="envVarTableRef"
                  :field-name="'envVar'"
                  :disabled="!hasEnvUpdatePermission"
                  @add="handleEnvVarAdd"
                  @update="handleEnvVarUpdate"
                  @delete="handleEnvVarDelete"
                />
              </TabPane>
              <TabPane key="cookies">
                <template #tab><Badge :show-zero="true" :count="envCookieCount" :styles="{ indicator: tabBadgeStyle }" :offset="[8, 0]">Cookie</Badge></template>
                <div class="tab-description">
                  {{ $t('components.envConfig.envCookieDesc') }}
                </div>
                <EnvironmentParameterTable
                  ref="envCookieTableRef"
                  :field-name="'cookies'"
                  :disabled="!hasEnvUpdatePermission"
                  @add="handleEnvVarAdd"
                  @update="handleEnvVarUpdate"
                  @delete="handleEnvVarDelete"
                />
              </TabPane>
              <TabPane key="headers">
                <template #tab><Badge :show-zero="true" :count="envHeaderCount" :styles="{ indicator: tabBadgeStyle }" :offset="[8, 0]">Header</Badge></template>
                <EnvironmentParameterTable
                  ref="envHeaderTableRef"
                  :field-name="'headers'"
                  :disabled="!hasEnvUpdatePermission"
                  @add="handleEnvVarAdd"
                  @update="handleEnvVarUpdate"
                  @delete="handleEnvVarDelete"
                />
              </TabPane>
              <TabPane key="serve">
                <template #tab><Badge :show-zero="true" :count="currentEnvServices.length" :styles="{ indicator: tabBadgeStyle }" :offset="[8, 0]">{{ $t('components.envConfig.service') }}</Badge></template>
                <Table
                  :columns="serviceColumns"
                  :data-source="currentEnvServices"
                  bordered
                  :pagination="false"
                >
                  <template #bodyCell="{ column, record, index }">
                    <template v-if="column.key === 'name'">
                      <span class="cell-text">{{ record.name || '-' }}</span>
                    </template>
                    <template v-else-if="column.key === 'address'">
                      <span class="cell-text">{{ record.address || '-' }}</span>
                    </template>
                    <template v-else-if="column.key === 'operation'">
                      <Space>
                        <Button
                          :disabled="!hasEnvUpdatePermission"
                          type="text"
                          size="small"
                          @click="editService(index)"
                        >{{ $t('components.envConfig.edit') }}</Button>
                        <Button
                          :disabled="!hasEnvUpdatePermission"
                          type="text"
                          danger
                          size="small"
                          @click="deleteService(index)"
                        >{{ $t('qa.common.delete') }}</Button>
                      </Space>
                    </template>
                  </template>
                </Table>
                <Button
                  :disabled="!hasEnvUpdatePermission"
                  type="dashed"
                  block
                  size="small"
                  @click="addService"
                  class="add-btn"
                >
                  <template #icon>
                    <icon-plus />
                  </template>
                  {{ $t('components.envConfig.addService') }}
                </Button>
              </TabPane>
              <TabPane key="database">
                <template #tab><Badge :show-zero="true" :count="currentEnvDatabases.length" :styles="{ indicator: tabBadgeStyle }" :offset="[8, 0]">{{ $t('components.envConfig.database') }}</Badge></template>
                <Table
                  :columns="databaseColumns"
                  :data-source="currentEnvDatabases"
                  bordered
                  :pagination="false"
                >
                  <template #bodyCell="{ column, record, index }">
                    <template v-if="column.key === 'dataBaseType'">
                      <Tag color="blue">{{ record.dataBaseType || 'MYSQL' }}</Tag>
                    </template>
                    <template v-else-if="column.key === 'name'">
                      <span class="cell-text">{{ record.name || '-' }}</span>
                    </template>
                    <template v-else-if="column.key === 'address'">
                      <span class="cell-text">{{ record.ip || '-' }}:{{ record.port || '-' }}</span>
                    </template>
                    <template v-else-if="column.key === 'dbName'">
                      <span class="cell-text">{{ record.dbName || '-' }}</span>
                    </template>
                    <template v-else-if="column.key === 'operation'">
                      <Space>
                        <Button
                          size="small"
                          variant="outlined"
                          :loading="testConnLoading === record.name"
                          @click="testDbConnection(record)"
                        >
                          {{ testConnLoading === record.name ? $t('components.envConfig.testing') : $t('components.envConfig.test') }}
                        </Button>
                        <Button
                          :disabled="!hasEnvUpdatePermission"
                          type="text"
                          size="small"
                          @click="editDatabase(index)"
                        >{{ $t('components.envConfig.edit') }}</Button>
                        <Button
                          :disabled="!hasEnvUpdatePermission"
                          type="text"
                          danger
                          size="small"
                          @click="deleteDatabase(index)"
                        >{{ $t('qa.common.delete') }}</Button>
                      </Space>
                    </template>
                  </template>
                </Table>
                <Button
                  :disabled="!hasEnvUpdatePermission"
                  type="dashed"
                  block
                  size="small"
                  @click="addDatabase"
                  class="add-btn"
                >
                  <template #icon>
                    <icon-plus />
                  </template>
                  {{ $t('components.envConfig.addDatabase') }}
                </Button>
              </TabPane>
            </Tabs>
          </div>
        </div>
      </div>
    </div>

    <!-- 新建环境弹窗 -->
    <Modal
      v-model:open="newEnvModalVisible"
      :title="$t('components.envConfig.newEnv')"
      width="400px"
      @ok="handleCreateEnvOk"
      @cancel="newEnvModalVisible = false"
    >
      <Form :model="newEnvForm" layout="vertical">
        <FormItem :label="$t('components.envConfig.envName')" required>
          <Input v-model:value="newEnvForm.envName" :placeholder="$t('components.envConfig.envNamePlaceholder')" />
        </FormItem>
      </Form>
    </Modal>

    <!-- 全局断言添加/编辑弹窗 -->
    <Modal
      v-model:open="assertModalVisible"
      :title="assertModalTitle"
      width="560px"
      @ok="handleAssertModalOk"
      @cancel="assertModalVisible = false"
    >
      <Form :model="assertForm" layout="vertical">
        <FormItem :label="$t('components.envConfig.assertName')" required>
          <Input v-model:value="assertForm.name" :placeholder="$t('components.envConfig.assertNamePlaceholder')" :disabled="!hasGlobalVarUpdatePermission" />
        </FormItem>
        <FormItem :label="$t('components.envConfig.assertTarget')" required>
          <Select v-model:value="assertForm.apiAssertType" :disabled="!hasGlobalVarUpdatePermission">
            <SelectOption value="BODY">{{ $t('components.envConfig.targetBody') }}</SelectOption>
            <SelectOption value="HEADER">{{ $t('components.envConfig.targetHeader') }}</SelectOption>
            <SelectOption value="STATUS_CODE">{{ $t('components.envConfig.targetStatusCode') }}</SelectOption>
            <SelectOption value="RESPONSE_TIME">{{ $t('components.envConfig.targetResponseTime') }}</SelectOption>
            <SelectOption value="CUSTOM">{{ $t('components.envConfig.targetCustom') }}</SelectOption>
          </Select>
        </FormItem>
        <FormItem :label="$t('components.envConfig.fieldLabel')">
          <Input
            v-model:value="assertForm.field"
            :placeholder="$t('components.envConfig.fieldPlaceholder')"
            :disabled="assertForm.apiAssertType === 'STATUS_CODE' || assertForm.apiAssertType === 'RESPONSE_TIME' || !hasGlobalVarUpdatePermission"
          />
        </FormItem>
        <FormItem :label="$t('components.envConfig.assertRelation')" required>
          <Select v-model:value="assertForm.assertRelationship" :disabled="!hasGlobalVarUpdatePermission">
            <SelectOption value="EQUALS">{{ $t('components.envConfig.relEquals') }}</SelectOption>
            <SelectOption value="NOT_EQUALS">{{ $t('components.envConfig.relNotEquals') }}</SelectOption>
            <SelectOption value="CONTAINS">{{ $t('components.envConfig.relContains') }}</SelectOption>
            <SelectOption value="NOT_CONTAINS">{{ $t('components.envConfig.relNotContains') }}</SelectOption>
            <SelectOption value="GT">{{ $t('components.envConfig.relGt') }}</SelectOption>
            <SelectOption value="LT">{{ $t('components.envConfig.relLt') }}</SelectOption>
            <SelectOption value="GE">{{ $t('components.envConfig.relGe') }}</SelectOption>
            <SelectOption value="LE">{{ $t('components.envConfig.relLe') }}</SelectOption>
            <SelectOption value="REGULAR">{{ $t('components.envConfig.relRegular') }}</SelectOption>
          </Select>
        </FormItem>
        <FormItem :label="$t('components.envConfig.expectedValue')" required>
          <Input v-model:value="assertForm.assertValue" :placeholder="$t('components.envConfig.expectedValuePlaceholder')" :disabled="!hasGlobalVarUpdatePermission" />
        </FormItem>
        <FormItem :label="$t('components.paramTable.status')">
          <Switch v-model:checked="assertForm.disabled" :checked-value="false" :un-checked-value="true" :disabled="!hasGlobalVarUpdatePermission" />
          <span style="margin-left: 8px">{{ assertForm.disabled ? $t('components.paramTable.disabled') : $t('components.paramTable.enabled') }}</span>
        </FormItem>
      </Form>
    </Modal>

    <!-- 服务新增/编辑弹窗 -->
    <Modal
      v-model:open="serviceModalVisible"
      :title="editingServiceIndex !== null ? $t('components.envConfig.editService') : $t('components.envConfig.addService')"
      width="480px"
      @ok="handleServiceModalOk"
      @cancel="serviceModalVisible = false"
    >
      <Form :model="serviceForm" layout="horizontal" :label-col="{ style: { width: '90px' } }">
        <FormItem :label="$t('components.envConfig.serviceName')" required>
          <Input v-model:value="serviceForm.name" :placeholder="$t('components.envConfig.serviceNamePlaceholder')" />
        </FormItem>
        <FormItem :label="$t('components.envConfig.serviceAddress')" required>
          <Input v-model:value="serviceForm.address" :placeholder="$t('components.envConfig.serviceAddressPlaceholder')" />
        </FormItem>
      </Form>
    </Modal>

    <!-- 数据库新增/编辑弹窗 -->
    <Modal
      v-model:open="dbModalVisible"
      :title="editingDbIndex !== null ? $t('components.envConfig.editDatabase') : $t('components.envConfig.addDatabase')"
      width="520px"
      @ok="handleDbModalOk"
      @cancel="dbModalVisible = false"
    >
      <div class="db-modal-footer">
        <Button
          variant="outlined"
          size="small"
          :loading="testConnLoading === dbForm.name"
          @click="testDbConnection(dbForm)"
        >
          {{ testConnLoading === dbForm.name ? $t('components.envConfig.testingConnection') : $t('components.envConfig.testConnection') }}
        </Button>
      </div>
      <Form :model="dbForm" layout="horizontal" :label-col="{ style: { width: '90px' } }">
        <FormItem :label="$t('components.envConfig.dbType')">
          <Select v-model:value="dbForm.dataBaseType" :placeholder="$t('components.envConfig.dbTypePlaceholder')">
            <!-- 仅保留后端已有 JDBC 驱动的类型（与 SUPPORTED_DATA_BASE_TYPES 一致） -->
            <SelectOption value="MYSQL">MySQL</SelectOption>
            <SelectOption value="POSTGRESQL">PostgreSQL</SelectOption>
            <SelectOption value="SQLSERVER">SQL Server</SelectOption>
            <SelectOption value="ORACLE">Oracle</SelectOption>
            <SelectOption value="OTHER">{{ $t('components.envConfig.other') }}</SelectOption>
          </Select>
        </FormItem>
        <FormItem :label="$t('components.envConfig.connName')" required>
          <Input v-model:value="dbForm.name" :placeholder="$t('components.envConfig.connNamePlaceholder')" />
        </FormItem>
        <FormItem :label="$t('components.envConfig.ipAddress')" required>
          <Input v-model:value="dbForm.ip" placeholder="127.0.0.1" />
        </FormItem>
        <FormItem :label="$t('components.envConfig.port')" required>
          <Input v-model:value="dbForm.port" placeholder="3306" />
        </FormItem>
        <FormItem :label="$t('components.envConfig.dbName')" required>
          <Input v-model:value="dbForm.dbName" :placeholder="$t('components.envConfig.dbNamePlaceholder')" />
        </FormItem>
        <FormItem :label="$t('components.envConfig.username')" required>
          <Input v-model:value="dbForm.userName" placeholder="root" />
        </FormItem>
        <FormItem :label="$t('components.envConfig.password')">
          <InputPassword v-model:value="dbForm.password" :placeholder="$t('components.envConfig.password')" />
        </FormItem>
        <FormItem :label="$t('components.envConfig.charset')">
          <Input v-model:value="dbForm.charset" placeholder="utf8mb4" />
        </FormItem>
        <FormItem :label="$t('components.envConfig.remark')">
          <Input v-model:value="dbForm.description" :placeholder="$t('components.envConfig.remarkPlaceholder')" />
        </FormItem>
      </Form>
    </Modal>
  </component>
</template>

<script setup lang="ts">
  import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue';
  import {
    App,
    Badge,
    Button,
    Dropdown,
    Form,
    FormItem,
    Input,
    InputPassword,
    Modal,
    Select,
    SelectOption,
    Space,
    Switch,
    Table,
    TabPane,
    Tabs,
    Tag,
    TextArea,
  } from 'antdv-next';
  import { useI18n } from 'vue-i18n';
  import {
    IconDelete,
    IconEdit,
    IconFile,
    IconFolder,
    IconMore,
    IconPlus,
    IconSettings,
  } from '@/ui/icons';
  import GlobalParameterTable from '@/components/env-config/components/GlobalParameterTable.vue';
  import EnvironmentParameterTable from '@/components/env-config/components/EnvironmentParameterTable.vue';
  import { GlobalVar } from '@/types/domain/api/GlobalVar';
  import { GlobalRequestVarType } from '@/types/domain/api/apiEnum/GlobalRequestVarType';
  import { AddEnvDTO } from '@/types/domain/api/dto/AddEnvDTO';
  import { Environment } from '@/types/domain/api/Environment';
  import { AssertParameter } from '@/types/domain/api/requestModel/AssertParameter';
  import {
    deleteGlobalVarById,
    getGlobalArgList,
    saveOrUpdateGlobalVar,
  } from '@/api/MyApi/globalVar';
  import { AddGlobalVarDTO } from '@/types/domain/api/dto/AddGlobalVarDTO';
  import {
    copyEnv,
    deleteEnvById,
    getEnvList,
    saveOrUpdate,
    testDbConnectionApi,
  } from '@/api/MyApi/environment';
  import usePermission from '@/hooks/permission';

  const { t } = useI18n();
  const { message, modal } = App.useApp();

  // Props & Emits
  const props = defineProps<{
    modelValue?: boolean;
    teamId?: number;
    inline?: boolean;
  }>();

  const emit = defineEmits<{
    (e: 'update:modelValue', visible: boolean): void;
    (
      e: 'save',
      data: { global: GlobalVar[]; environments: Environment[] }
    ): void;
    // 全局参数相关事件
    (e: 'addGlobalVar', type: GlobalRequestVarType, data: any): void;
    (
      e: 'updateGlobalVar',
      type: GlobalRequestVarType,
      id: number,
      data: any
    ): void;
    (e: 'deleteGlobalVar', type: GlobalRequestVarType, id: number): void;
    // 全局断言相关事件
    (e: 'addGlobalAssert', data: any): void;
    (e: 'updateGlobalAssert', id: number, data: any): void;
    (e: 'deleteGlobalAssert', id: number): void;
    // 全局脚本相关事件
    (
      e: 'saveGlobalScript',
      teamId: number,
      preScript: string,
      postScript: string
    ): void;
  }>();

  const globalArgList = ref<GlobalVar[]>([]);
  const envList = ref<Environment[]>([]);

  // 显示状态
  const visible = ref(props.modelValue);

  // 页面模式 / 弹窗模式容器
  const inline = computed(() => props.inline === true);
  const wrapperComponent = computed(() => (inline.value ? 'div' : Modal));
  const wrapperProps = computed(() => {
    if (inline.value) {
      return { class: 'env-manager-page' };
    }
    return {
      open: visible.value,
      'onUpdate:open': (v: boolean) => {
        visible.value = v;
        emit('update:modelValue', v);
      },
      title: t('components.navbar.envManagement'),
      width: '1000px',
      styles: { body: { padding: '0', height: '600px' } },
      footer: false,
      onCancel: handleCancel,
    };
  });

  // 左侧选中状态
  const selectedType = ref<'global' | 'env'>('global');
  const selectedKey = ref<string>('params');
  const selectedEnvId = ref<number | null>(null);

  // Tab 激活状态
  const globalParamsActiveTab = ref<GlobalRequestVarType>(
    GlobalRequestVarType.COOKIE
  );
  const globalScriptActiveTab = ref('pre');
  const envActiveTab = ref('envVar');

  // 全局数据（按类型分组）
  const globalCookies = ref<GlobalVar[]>([]);
  const globalHeaders = ref<GlobalVar[]>([]);
  const globalVariables = ref<GlobalVar[]>([]);
  const globalAsserts = ref<GlobalVar[]>([]);
  const globalPreScript = ref('');
  const globalPostScript = ref('');

  // 环境列表
  let nextEnvId = 3;

  // 当前环境名称
  const currentEnvName = computed(() => {
    const env = envList.value.find((e) => e.id === selectedEnvId.value);
    return env?.envName || '';
  });

  // 当前环境数据
  const currentEnvData = ref<Environment | null>(null);

  // Table Refs
  const globalCookieTableRef = ref();
  const globalHeaderTableRef = ref();
  const globalVariableTableRef = ref();
  const envVarTableRef = ref();
  const envCookieTableRef = ref();
  const envHeaderTableRef = ref();

  // 权限
  const permission = usePermission();
  const hasEnvCreatePermission = computed(() => permission.hasPermission('auto:env:create'));
  const hasEnvUpdatePermission = computed(() => permission.hasPermission('auto:env:update'));
  const hasEnvDeletePermission = computed(() => permission.hasPermission('auto:env:delete'));
  const hasGlobalVarUpdatePermission = computed(() => permission.hasPermission('auto:globalvar:update'));
  const hasAnyEnvPermission = computed(() =>
    hasEnvCreatePermission.value || hasEnvUpdatePermission.value || hasEnvDeletePermission.value
  );

  // 当前环境服务/数据库列表（计算属性）
  const currentEnvServices = computed(() => currentEnvData.value?.serve || []);
  const currentEnvDatabases = computed(() => currentEnvData.value?.dbs || []);
  // tab 徽标统一样式（灰色中性，不用默认红色——计数是信息展示而非告警）
  const tabBadgeStyle = {
    backgroundColor: '#f2f3f5',
    color: '#4e5969',
    boxShadow: 'none',
  };
  // 环境详情 tab 徽标计数
  const envVarCount = computed(() => currentEnvData.value?.envVar?.length || 0);
  const envCookieCount = computed(() => currentEnvData.value?.cookies?.length || 0);
  const envHeaderCount = computed(() => currentEnvData.value?.headers?.length || 0);

  // 弹窗状态
  const newEnvModalVisible = ref(false);
  const newEnvForm = ref(new AddEnvDTO());

  // 表格列定义
  const serviceColumns = computed(() => [
    { title: t('components.envConfig.serviceName'), key: 'name' },
    { title: t('components.envConfig.serviceAddress'), key: 'address' },
    { title: t('qa.common.operation'), key: 'operation', width: '130px' },
  ]);

  const databaseColumns = computed(() => [
    { title: t('components.envConfig.connName'), key: 'name', width: '140px' },
    { title: t('components.envConfig.dbType'), key: 'dataBaseType', width: '100px' },
    { title: t('components.envConfig.hostAddress'), key: 'address' },
    { title: t('components.envConfig.dbName'), key: 'dbName' },
    { title: t('qa.common.operation'), key: 'operation', width: '160px' },
  ]);

  const assertColumns = computed(() => [
    { title: t('components.paramTable.status'), key: 'status', width: 80 },
    { title: t('components.envConfig.assertName'), key: 'name', width: 150 },
    { title: t('components.envConfig.assertRule'), key: 'rule' },
    { title: t('qa.common.operation'), key: 'operation', width: 120 },
  ]);

  // ========== 数据库连接测试 ==========
  const testConnLoading = ref<string | null>(null);
  const testConnResult = ref<{
    success: boolean;
    message: string;
    dbVersion?: string;
    latencyMs?: number;
  } | null>(null);

  const testDbConnection = async (record: any) => {
    if (!record.ip || !record.port || !record.userName) {
      message.warning(t('components.envConfig.fillDbInfo'));
      return;
    }
    testConnLoading.value = record.name;
    testConnResult.value = null;
    try {
      const { data } = await testDbConnectionApi({
        dataBaseType: record.dataBaseType || 'MYSQL',
        name: record.name,
        dbName: record.dbName,
        ip: record.ip,
        port: record.port,
        userName: record.userName,
        password: record.password,
        charset: record.charset || 'utf8mb4',
      });
      testConnResult.value = data;
      if (data.success) {
        message.success(t('components.envConfig.connectSuccess', { version: data.dbVersion || '', latency: data.latencyMs }));
      } else {
        message.error(data.message || t('components.envConfig.connectFailed'));
      }
    } catch (e: any) {
      testConnResult.value = {
        success: false,
        message: e?.msg || e?.response?.data?.msg || e?.message || t('components.envConfig.connectFailed'),
      };
      message.error(testConnResult.value.message || t('components.envConfig.connectFailed'));
    } finally {
      testConnLoading.value = null;
    }
  };

  // ========== 全局参数 CRUD 操作 ==========

  const loadGlobalVars = async () => {
    // 重新获取全局参数列表
    const { data } = await getGlobalArgList(props.teamId as number);
    globalArgList.value = data;
    classifyGlobalArgs();
  };

  const loadEnvList = async () => {
    // 获取环境列表
    const { data } = await getEnvList(props.teamId as number);
    envList.value = data;
    classifyEnvArgs();
  };

  const handleGlobalVarAdd = async (type: GlobalRequestVarType, data: any) => {
    if (!hasGlobalVarUpdatePermission.value) return;
    if (!props.teamId) return;
    console.log(
      `[新增全局参数] type: ${type}, teamId: ${props.teamId}, data:`,
      data
    );

    const addDTO = new AddGlobalVarDTO();
    addDTO.teamId = props.teamId;
    addDTO.type = type;
    addDTO.name = data.name;
    addDTO.value = data.value;

    // 添加全局参数
    const res = await saveOrUpdateGlobalVar(addDTO);
    await loadGlobalVars();
  };

  const handleGlobalVarUpdate = async (
    type: GlobalRequestVarType,
    id: number,
    data: any
  ) => {
    if (!hasGlobalVarUpdatePermission.value) return;
    const updateDTO = new AddGlobalVarDTO();
    updateDTO.id = id;
    updateDTO.teamId = props.teamId;
    updateDTO.type = type;
    updateDTO.name = data.name;
    updateDTO.value = data.value;
    updateDTO.disabled = data.disabled;
    // 添加全局参数
    const res = await saveOrUpdateGlobalVar(updateDTO);
    await loadGlobalVars();
  };

  const handleGlobalVarDelete = async (
    type: GlobalRequestVarType,
    id: number
  ) => {
    if (!hasGlobalVarUpdatePermission.value) return;
    const res = await deleteGlobalVarById(id);
    await loadGlobalVars();
  };

  const getTypeName = (type: GlobalRequestVarType): string => {
    switch (type) {
      case GlobalRequestVarType.COOKIE:
        return 'Cookie';
      case GlobalRequestVarType.HEADER:
        return 'Header';
      case GlobalRequestVarType.VARIABLE:
        return t('components.envConfig.variable');
      case GlobalRequestVarType.ASSERT:
        return t('components.envConfig.assert');
      default:
        return t('components.envConfig.param');
    }
  };

  // 断言相关映射
  const assertTypeMap = computed<Record<string, string>>(() => ({
    HEADER: t('components.envConfig.targetHeader'),
    BODY: t('components.envConfig.targetBody'),
    STATUS_CODE: t('components.envConfig.targetStatusCode'),
    RESPONSE_TIME: t('components.envConfig.targetResponseTime'),
    CUSTOM: t('components.envConfig.targetCustom'),
  }));

  const assertRelationMap = computed<Record<string, string>>(() => ({
    EQUALS: t('components.envConfig.relEquals'),
    NOT_EQUALS: t('components.envConfig.relNotEquals'),
    CONTAINS: t('components.envConfig.relContains'),
    NOT_CONTAINS: t('components.envConfig.relNotContains'),
    GT: t('components.envConfig.relGt'),
    LT: t('components.envConfig.relLt'),
    GE: t('components.envConfig.relGe'),
    LE: t('components.envConfig.relLe'),
    REGULAR: t('components.envConfig.relRegular'),
  }));

  // 全局断言弹窗
  const assertModalVisible = ref(false);
  const assertEditId = ref<number | null>(null);
  const assertModalTitle = computed(() =>
    assertEditId.value
      ? t('components.envConfig.editGlobalAssert')
      : t('components.envConfig.addGlobalAssert')
  );
  const assertForm = reactive({
    name: '',
    apiAssertType: 'BODY',
    field: '',
    assertRelationship: 'EQUALS',
    assertValue: '',
    disabled: false,
  });

  const resetAssertForm = () => {
    assertForm.name = '';
    assertForm.apiAssertType = 'BODY';
    assertForm.field = '';
    assertForm.assertRelationship = 'EQUALS';
    assertForm.assertValue = '';
    assertForm.disabled = false;
    assertEditId.value = null;
  };

  const getAssertSummary = (globalVar: GlobalVar): string => {
    if (!globalVar.globalAssert || globalVar.globalAssert.length === 0) return '-';
    const rule = globalVar.globalAssert[0];
    const type = assertTypeMap.value[rule.apiAssertType as string] || rule.apiAssertType;
    const relation = assertRelationMap.value[rule.assertRelationship as string] || rule.assertRelationship;
    return `${type} ${rule.field ? '[' + rule.field + ']' : ''} ${relation} ${rule.assertValue}`;
  };

  // ========== 全局断言 CRUD 操作 ==========

  const openAddAssertModal = () => {
    resetAssertForm();
    assertModalVisible.value = true;
  };

  const openEditAssertModal = (index: number) => {
    const globalVar = globalAsserts.value[index];
    if (!globalVar) return;
    assertEditId.value = globalVar.id || null;
    assertForm.name = globalVar.name || '';
    assertForm.disabled = globalVar.disabled || false;
    if (globalVar.globalAssert && globalVar.globalAssert.length > 0) {
      const rule = globalVar.globalAssert[0];
      assertForm.apiAssertType = rule.apiAssertType || 'BODY';
      assertForm.field = rule.field || '';
      assertForm.assertRelationship = rule.assertRelationship || 'EQUALS';
      assertForm.assertValue = rule.assertValue || '';
    }
    assertModalVisible.value = true;
  };

  const saveGlobalAssert = async () => {
    if (!hasGlobalVarUpdatePermission.value) return;
    if (!props.teamId) return;
    if (!assertForm.name.trim()) {
      message.warning(t('components.envConfig.assertNamePlaceholder'));
      return;
    }

    const assertParam = new AssertParameter();
    assertParam.apiAssertType = assertForm.apiAssertType as any;
    assertParam.field = assertForm.field;
    assertParam.assertRelationship = assertForm.assertRelationship as any;
    assertParam.assertValue = assertForm.assertValue;
    assertParam.disabled = assertForm.disabled;

    const dto = new AddGlobalVarDTO();
    dto.teamId = props.teamId;
    dto.type = GlobalRequestVarType.ASSERT;
    dto.name = assertForm.name.trim();
    dto.disabled = assertForm.disabled;
    dto.globalAssert = [assertParam];

    if (assertEditId.value) {
      dto.id = assertEditId.value;
    }

    const res = await saveOrUpdateGlobalVar(dto);
    if (res.code === 200) {
      message.success(assertEditId.value ? t('components.common.updateSuccess') : t('components.common.addSuccess'));
      assertModalVisible.value = false;
      await loadGlobalVars();
    }
  };

  const handleAssertModalOk = () => {
    saveGlobalAssert();
    assertModalVisible.value = false;
  };

  const handleAssertDelete = async (index: number) => {
    if (!hasGlobalVarUpdatePermission.value) return;
    const globalVar = globalAsserts.value[index];
    if (!globalVar) return;
    modal.confirm({
      title: t('components.common.deleteTitle'),
      content: t('components.envConfig.deleteAssertContent', { name: globalVar.name }),
      onOk: async () => {
        if (globalVar.id) {
          await deleteGlobalVarById(globalVar.id);
          await loadGlobalVars();
        }
      },
    });
  };

  const handleAssertStatusChange = async (globalVar: GlobalVar) => {
    if (!hasGlobalVarUpdatePermission.value) return;
    if (!globalVar.id || !props.teamId) return;
    const dto = new AddGlobalVarDTO();
    dto.id = globalVar.id;
    dto.teamId = props.teamId;
    dto.type = GlobalRequestVarType.ASSERT;
    dto.name = globalVar.name;
    dto.disabled = globalVar.disabled;
    dto.globalAssert = globalVar.globalAssert;
    await saveOrUpdateGlobalVar(dto);
    message.success(t('components.envConfig.statusUpdateSuccess'));
  };

  // ========== 全局脚本操作 ==========

  const loadGlobalScript = async () => {
    if (!props.teamId) return;
    console.log(`[加载全局脚本] teamId: ${props.teamId}`);
  };

  const saveGlobalScript = async () => {
    if (!hasGlobalVarUpdatePermission.value) return;
    if (!props.teamId) return;
    console.log(
      `[保存全局脚本] teamId: ${props.teamId}, preScript: ${globalPreScript.value}, postScript: ${globalPostScript.value}`
    );
    emit(
      'saveGlobalScript',
      props.teamId,
      globalPreScript.value,
      globalPostScript.value
    );
    message.success(t('components.envConfig.scriptSaveSuccess'));
  };

  // 根据type分组获取参数
  const getParamsByType = (type: GlobalRequestVarType): GlobalVar[] => {
    if (globalArgList && globalArgList.value.length > 0) {
      return globalArgList.value.filter((arg) => arg.type === type);
    }
    return [];
  };

  // ========== 环境配置操作（每次操作都保存整个环境） ==========

  // 保存当前环境到后端
  const saveCurrentEnvironment = async () => {
    if (!hasEnvUpdatePermission.value) return;
    if (!currentEnvData.value || !selectedEnvId.value) return;

    const updateData: Partial<Environment> = {
      id: selectedEnvId.value,
      envName: currentEnvData.value.envName,
      teamId: currentEnvData.value.teamId ?? props.teamId,
      envVar: currentEnvData.value.envVar,
      cookies: currentEnvData.value.cookies,
      headers: currentEnvData.value.headers,
      serve: currentEnvData.value.serve,
      dbs: currentEnvData.value.dbs,
    };

    console.log(
      `[保存环境配置] envId: ${selectedEnvId.value}, data:`,
      updateData
    );
    const res = await saveOrUpdate(updateData);
    if (res.code === 200) {
      message.success(t('components.common.saveSuccess'));
      // 重新获取环境列表
      await loadEnvList();
    }
    // 更新本地列表
    const index = envList.value.findIndex((e) => e.id === selectedEnvId.value);
    if (index !== -1) {
      envList.value[index] = { ...currentEnvData.value };
    }
  };

  // 环境变量操作（触发保存整个环境）
  const handleEnvVarAdd = async (fieldName: string, data: any) => {
    if (!hasEnvUpdatePermission.value) return;
    if (!currentEnvData.value) return;
    // 添加到当前环境数据
    const currentList = currentEnvData.value[fieldName] || [];
    const uuid = Math.floor(100000000 + Math.random() * 900000000);
    currentEnvData.value[fieldName] = [
      ...currentList,
      {
        id: uuid,
        name: data.name,
        value: data.value,
        disabled: data.disabled || false,
      },
    ];
    // 保存整个环境
    await saveCurrentEnvironment();
  };

  const handleEnvVarUpdate = async (
    fieldName: string,
    index: number,
    data: any
  ) => {
    if (!hasEnvUpdatePermission.value) return;
    if (!currentEnvData.value) return;

    // 更新当前环境数据
    const currentList = currentEnvData.value[fieldName] || [];
    if (currentList[index]) {
      currentList[index] = { ...currentList[index], ...data };
      currentEnvData.value[fieldName] = [...currentList];
    }

    // 保存整个环境
    await saveCurrentEnvironment();
  };

  const handleEnvVarDelete = async (fieldName: string, index: number) => {
    if (!hasEnvUpdatePermission.value) return;
    if (!currentEnvData.value) return;

    // 从当前环境数据中删除
    const currentList = currentEnvData.value[fieldName] || [];
    currentList.splice(index, 1);
    currentEnvData.value[fieldName] = [...currentList];

    // 保存整个环境
    await saveCurrentEnvironment();
  };

  // 服务操作（新增/编辑走弹窗，与数据库一致）
  const serviceModalVisible = ref(false);
  const editingServiceIndex = ref<number | null>(null);
  const serviceForm = reactive({
    id: undefined as number | undefined,
    name: '',
    address: '',
  });

  const addService = () => {
    if (!hasEnvUpdatePermission.value) return;
    if (!currentEnvData.value) return;
    editingServiceIndex.value = null;
    serviceForm.id = undefined;
    serviceForm.name = '';
    serviceForm.address = '';
    serviceModalVisible.value = true;
  };

  const editService = (index: number) => {
    if (!hasEnvUpdatePermission.value) return;
    const serve = currentEnvData.value?.serve?.[index];
    if (!serve) return;
    editingServiceIndex.value = index;
    serviceForm.id = serve.id;
    serviceForm.name = serve.name || '';
    serviceForm.address = serve.address || '';
    serviceModalVisible.value = true;
  };

  const saveServiceForm = async () => {
    if (!serviceForm.name?.trim() || !serviceForm.address?.trim()) {
      message.warning(t('components.envConfig.serviceFormIncomplete'));
      return;
    }
    if (!currentEnvData.value) return;
    const services = [...(currentEnvData.value.serve || [])];
    if (editingServiceIndex.value !== null) {
      // 编辑：保留原 id（接口调试里按 serve.id 选中的引用不断）
      services[editingServiceIndex.value] = {
        ...services[editingServiceIndex.value],
        name: serviceForm.name.trim(),
        address: serviceForm.address.trim(),
      };
    } else {
      const randomId = Math.floor(100000000 + Math.random() * 900000000);
      services.push({ id: randomId, name: serviceForm.name.trim(), address: serviceForm.address.trim() });
    }
    currentEnvData.value.serve = services;
    await saveCurrentEnvironment();
    message.success(editingServiceIndex.value !== null ? t('components.envConfig.serviceUpdateSuccess') : t('components.envConfig.serviceAddSuccess'));
    serviceModalVisible.value = false;
  };

  const handleServiceModalOk = () => {
    saveServiceForm();
    serviceModalVisible.value = false;
  };

  const deleteService = async (index: number) => {
    if (!hasEnvUpdatePermission.value) return;
    if (!currentEnvData.value?.serve) return;
    const services = [...currentEnvData.value.serve];
    services.splice(index, 1);
    currentEnvData.value.serve = services;
    await saveCurrentEnvironment();
    message.success(t('components.envConfig.serviceDeleteSuccess'));
  };

  // 数据库操作
  const dbModalVisible = ref(false);
  const editingDbIndex = ref<number | null>(null);
  const dbForm = reactive({
    dataBaseType: 'MYSQL',
    name: '',
    dbName: '',
    ip: '',
    port: '',
    userName: '',
    password: '',
    charset: 'utf8mb4',
    description: '',
  });

  const addDatabase = () => {
    if (!hasEnvUpdatePermission.value) return;
    editingDbIndex.value = null;
    dbForm.dataBaseType = 'MYSQL';
    dbForm.name = '';
    dbForm.dbName = '';
    dbForm.ip = '';
    dbForm.port = '';
    dbForm.userName = '';
    dbForm.password = '';
    dbForm.charset = 'utf8mb4';
    dbForm.description = '';
    testConnResult.value = null;
    dbModalVisible.value = true;
  };

  const editDatabase = (index: number) => {
    if (!hasEnvUpdatePermission.value) return;
    const db = currentEnvData.value?.dbs?.[index];
    if (!db) return;
    editingDbIndex.value = index;
    dbForm.dataBaseType = db.dataBaseType || 'MYSQL';
    dbForm.name = db.name || '';
    dbForm.dbName = db.dbName || '';
    dbForm.ip = db.ip || '';
    dbForm.port = db.port || '';
    dbForm.userName = db.userName || '';
    dbForm.password = db.password || '';
    dbForm.charset = db.charset || 'utf8mb4';
    dbForm.description = db.description || '';
    testConnResult.value = null;
    dbModalVisible.value = true;
  };

  const saveDbForm = async () => {
    if (!dbForm.name || !dbForm.ip || !dbForm.port || !dbForm.dbName || !dbForm.userName) {
      message.warning(t('components.envConfig.dbFormIncomplete'));
      return;
    }
    if (!currentEnvData.value) return;
    const databases = [...(currentEnvData.value.dbs || [])];
    const entry = { ...dbForm };
    if (editingDbIndex.value !== null) {
      databases[editingDbIndex.value] = entry;
    } else {
      databases.push(entry);
    }
    currentEnvData.value.dbs = databases;
    await saveCurrentEnvironment();
    message.success(editingDbIndex.value !== null ? t('components.envConfig.dbUpdateSuccess') : t('components.envConfig.dbAddSuccess'));
    dbModalVisible.value = false;
  };

  const handleDbModalOk = () => {
    saveDbForm();
    dbModalVisible.value = false;
  };

  const deleteDatabase = async (index: number) => {
    if (!hasEnvUpdatePermission.value) return;
    if (!currentEnvData.value?.dbs) return;
    const databases = [...currentEnvData.value.dbs];
    databases.splice(index, 1);
    currentEnvData.value.dbs = databases;
    await saveCurrentEnvironment();
    message.success(t('components.envConfig.dbDeleteSuccess'));
  };

  const getEnvFieldName = (fieldName: string): string => {
    switch (fieldName) {
      case 'envVar':
        return t('components.envConfig.envVar');
      case 'cookies':
        return 'Cookie';
      case 'headers':
        return 'Header';
      default:
        return fieldName;
    }
  };

  // ========== 环境操作 ==========

  const selectGlobalItem = (key: string) => {
    selectedType.value = 'global';
    selectedKey.value = key;
  };

  /**
   * 选择要编辑的环境
   * @param envId
   */
  const selectEnv = (envId: number) => {
    selectedType.value = 'env';
    selectedEnvId.value = envId;
    const env = envList.value.find((e) => e.id === envId);
    if (env) {
      currentEnvData.value = JSON.parse(JSON.stringify(env));
      nextTick(() => {
        classifyEnvArgs();
      });
    }
  };

  const buildEnvMenuItems = () => [
    { key: 'rename', label: t('components.envConfig.rename') },
    { key: 'copy', label: t('components.envConfig.copy') },
    { key: 'delete', label: t('qa.common.delete'), danger: true },
  ];

  const handleEnvMenuClick = (key: string, env: Environment) => {
    handleEnvAction(key, env);
  };

  const handleEnvAction = async (key: string, env: Environment) => {
    if (key === 'copy') {
      if (!hasEnvCreatePermission.value) return;
      console.log(`[复制环境] env:`, env);
      const { data } = await copyEnv(env.id);
      if (data) {
        await loadEnvList();
        if (envList.value.length > 0) {
          selectEnv(data);
        } else {
          selectGlobalItem('params');
        }
      }
    } else if (key === 'delete') {
      if (!hasEnvDeletePermission.value) return;
      modal.confirm({
        title: t('components.common.deleteTitle'),
        content: t('components.envConfig.deleteEnvContent', { name: env.envName }),
        onOk: async () => {
          if (!env.id) return;
          await deleteEnvById(env.id);
          await loadEnvList();
          if (selectedEnvId.value === env.id) {
            if (envList.value.length > 0) {
              selectEnv(envList.value[0].id);
            } else {
              selectGlobalItem('params');
            }
          }
        },
      });
    }
  };

  const handleCreateEnvOk = () => {
    createNewEnv();
    newEnvModalVisible.value = false;
  };

  const openNewEnvModal = () => {
    newEnvForm.value.envName = '';
    newEnvModalVisible.value = true;
  };

  const createNewEnv = async () => {
    if (!hasEnvCreatePermission.value) return;
    if (!newEnvForm.value.envName.trim()) {
      message.warning(t('components.envConfig.envNameRequired'));
      return;
    }
    if (envList.value.some((e) => e.envName === newEnvForm.value.envName)) {
      message.warning(t('components.envConfig.envNameExists'));
      return;
    }

    const addEnvDTO = new AddEnvDTO();
    addEnvDTO.envName = newEnvForm.value.envName;
    addEnvDTO.teamId = props.teamId;
    const res = await saveOrUpdate(addEnvDTO);
    if (res.code === 200) {
      message.success(t('components.common.createSuccess'));
      newEnvModalVisible.value = false;
      // 重新获取环境列表
      await loadEnvList();
      selectEnv(res.data);
    } else {
      message.error(t('components.common.createFailed'));
      return;
    }
  };

  // ========== 初始化数据 ==========

  const initData = async () => {
    try {
      const res = await getGlobalArgList(props.teamId as number);
      globalArgList.value = res.data || [];
    } catch (e) {
      globalArgList.value = [];
    }

    try {
      const { data } = await getEnvList(props.teamId as number);
      envList.value = data || [];
    } catch (e) {
      envList.value = [];
    }

    nextEnvId = 3;
    classifyEnvArgs();
    classifyGlobalArgs();
  };

  const classifyGlobalArgs = () => {
    globalCookies.value = getParamsByType(GlobalRequestVarType.COOKIE);
    globalHeaders.value = getParamsByType(GlobalRequestVarType.HEADER);
    globalVariables.value = getParamsByType(GlobalRequestVarType.VARIABLE);
    globalAsserts.value = getParamsByType(GlobalRequestVarType.ASSERT);
  };

  const classifyEnvArgs = () => {
    // 刷新子组件数据
    if (envVarTableRef.value) {
      envVarTableRef.value.setData(currentEnvData.value?.envVar || []);
    }
    if (envCookieTableRef.value) {
      envCookieTableRef.value.setData(currentEnvData.value?.cookies || []);
    }
    if (envHeaderTableRef.value) {
      envHeaderTableRef.value.setData(currentEnvData.value?.headers || []);
    }
  };
  const handleCancel = () => {
    visible.value = false;
    emit('update:modelValue', false);
  };

  // 监听弹窗打开
  watch(
    () => props.modelValue,
    async (val) => {
      visible.value = val;
      if (val) {
        await initData();
      }
    },
    {
      deep: true,
      immediate: true,
    }
  );
  // 页面模式下直接加载数据
  onMounted(async () => {
    if (inline.value) {
      await initData();
    }
  });
</script>

<style scoped lang="scss">
  .env-manager-layout {
    display: flex;
    height: 600px;

    .left-menu {
      width: 220px;
      display: flex;
      flex-direction: column;
      background-color: transparent;

      .menu-header {
        display: flex;
        justify-content: space-between;
        align-items: center;
        padding: 12px 16px;
        font-weight: 500;
        color: #1d2129;

        .title {
          font-size: 14px;
        }
      }

      .menu-item {
        display: flex;
        align-items: center;
        padding: 10px 16px;
        margin: 0 8px;
        border-radius: 4px;
        cursor: pointer;
        transition: all 0.2s;
        color: #4e5969;

        &:hover {
          background-color: #f2f3f5;
        }

        &.active {
          background-color: #e8f3ff;
          color: #1677ff;
        }

        .menu-icon {
          margin-right: 8px;
          font-size: 16px;
        }

        &.env-item {
          justify-content: space-between;

          .env-name {
            flex: 1;
            overflow: hidden;
            text-overflow: ellipsis;
            white-space: nowrap;
          }

          .env-actions {
            opacity: 0;
            transition: opacity 0.2s;
            padding: 0 4px;
          }

          &:hover .env-actions {
            opacity: 1;
          }
        }
      }

      .menu-divider {
        height: 1px;
        background-color: #e5e6eb;
        margin: 8px 12px;
      }

      .env-list {
        flex: 1;
        overflow-y: auto;
      }

      .add-env-btn {
        margin: 12px;
        width: calc(100% - 24px);
      }
    }

    .right-content {
      flex: 1;
      overflow-y: auto;
      padding: 16px;

      .content-panel {
        height: 100%;
        display: flex;
        flex-direction: column;

        .panel-header {
          display: flex;
          justify-content: space-between;
          align-items: center;
          margin-bottom: 16px;
          padding-bottom: 12px;
          border-bottom: 1px solid #e5e6eb;

          .title {
            font-size: 16px;
            font-weight: 500;
            color: #1d2129;
          }
        }

        .panel-body {
          flex: 1;

          .tab-description {
            font-size: 12px;
            color: #86909c;
            margin-bottom: 12px;
            padding: 8px 12px;
            background-color: #f7f8fa;
            border-radius: 4px;
          }

          .assert-list {
            .assert-item {
              margin-bottom: 16px;
              padding: 12px;
              background-color: #f7f8fa;
              border-radius: 4px;

              .assert-header {
                display: flex;
                justify-content: space-between;
                align-items: center;
                margin-bottom: 12px;
              }

              .assert-expression {
                margin-bottom: 8px;
              }

              .assert-message {
                margin-top: 8px;
              }
            }
          }

          .add-btn {
            margin-top: 12px;
          }
        }

        .env-detail {
          .env-section {
            margin-bottom: 24px;
          }
        }
      }
    }
  }
  .env-manager-page {
    width: 100%;
    height: 100%;

    .env-manager-layout {
      height: 100%;
      gap: 12px;

      // 与接口测试其它页面（API 测试/API 场景/数据模板）左侧树宽度统一为 a-col span=3
      .left-menu {
        width: 12.5%;
        background-color: #fff;
        border-radius: 4px;
        border: 1px solid #e5e6eb;
      }

      .right-content {
        background-color: #fff;
        border-radius: 4px;
        border: 1px solid #e5e6eb;
      }
    }
  }

  .cell-text {
    font-size: 13px;
    color: #4e5969;
    word-break: break-all;
  }

  .db-modal-footer {
    display: flex;
    align-items: center;
    margin-bottom: 16px;
  }
</style>
