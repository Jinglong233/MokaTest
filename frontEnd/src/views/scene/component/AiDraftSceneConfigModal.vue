<template>
  <Modal
      :open="visible"
      title="场景配置"
      :width="680"
      ok-text="确定"
      cancel-text="取消"
      :mask-closable="false"
      @ok="onOk"
      @cancel="emit('update:visible', false)"
  >
    <Alert type="info" show-icon style="margin-bottom: 12px"
           message="回放验证与保存场景将使用此处选择的场景配置；步骤通用设置会在回放时应用到草稿步骤上。"/>
    <Form :model="form" :label-col="{ style: { width: '120px' } }" label-align="left">
      <Tabs default-active-key="run">
        <TabPane key="run" tab="运行配置">
          <FormItem label="运行环境">
            <Select v-model:value="form.envId" allow-clear placeholder="不指定环境（仅注入全局变量）" style="width: 100%">
              <SelectOption v-for="env in envList" :key="env.id" :value="env.id">{{ env.envName || env.name }}</SelectOption>
            </Select>
          </FormItem>
          <FormItem label="浏览器类型" required>
            <Select v-model:value="form.sceneBrowserConfig.browserType">
              <SelectOption value="CHROME">Chrome</SelectOption>
              <SelectOption value="EDGE">Edge</SelectOption>
              <SelectOption value="FIREFOX">Firefox</SelectOption>
              <SelectOption value="SAFARI">Safari</SelectOption>
            </Select>
          </FormItem>
          <FormItem label="运行方式" required>
            <Select v-model:value="form.sceneBrowserConfig.runningType">
              <SelectOption value="NORMAL">有头模式（显示浏览器窗口）</SelectOption>
              <SelectOption value="HEADLESS">无头模式（后台运行）</SelectOption>
            </Select>
          </FormItem>
          <FormItem label="窗口模式" required>
            <Select v-model:value="form.sceneBrowserConfig.windowMode">
              <SelectOption value="MAXIMIZE">最大化</SelectOption>
              <SelectOption value="CUSTOMSIZE">自定义尺寸</SelectOption>
            </Select>
          </FormItem>
          <FormItem v-if="form.sceneBrowserConfig.windowMode === 'CUSTOMSIZE'" label="窗口尺寸" required>
            <Input v-model:value="form.sceneBrowserConfig.windowSize" placeholder="例如 1440x900"/>
          </FormItem>
          <FormItem label="设备类型" required>
            <Select v-model:value="form.sceneBrowserConfig.deviceType">
              <SelectOption value="PC">PC</SelectOption>
              <SelectOption value="MOBILE">移动端</SelectOption>
            </Select>
          </FormItem>
        </TabPane>
        <TabPane key="common" tab="步骤通用设置">
          <FormItem label="默认超时时间" required>
            <InputNumber :precision="0" :controls="false" :min="0" v-model:value="form.setting.timeout" style="width: 100%">
              <template #suffix>秒</template>
            </InputNumber>
          </FormItem>
          <FormItem label="执行前等待" required>
            <InputNumber :precision="0" :controls="false" :min="0" v-model:value="form.setting.preExecuteWaitingTime" style="width: 100%">
              <template #suffix>秒</template>
            </InputNumber>
          </FormItem>
          <FormItem label="执行后等待" required>
            <InputNumber :precision="0" :controls="false" :min="0" v-model:value="form.setting.waitingTimeAfterExecution" style="width: 100%">
              <template #suffix>秒</template>
            </InputNumber>
          </FormItem>
          <FormItem label="截图策略" required>
            <Select v-model:value="form.setting.screenshotConfiguration">
              <SelectOption value="NOT_SCREENSHOT">不截图</SelectOption>
              <SelectOption value="SCREENSHOT">每步截图</SelectOption>
              <SelectOption value="SCREENSHOT_EXCEPTION">异常时截图</SelectOption>
            </Select>
          </FormItem>
          <FormItem label="错误处理策略" required>
            <Select v-model:value="form.setting.errorHandlingStrategy">
              <SelectOption value="STOP">失败后停止</SelectOption>
              <SelectOption value="IGNORE">忽略错误继续执行</SelectOption>
            </Select>
          </FormItem>
        </TabPane>
      </Tabs>
    </Form>
  </Modal>
</template>

<script lang="ts" setup>
import {reactive, watch} from 'vue';
import {Alert, App, Form, FormItem, Input, InputNumber, Modal, Select, SelectOption, TabPane, Tabs} from 'antdv-next';
import {defaultDraftSceneSetting} from './useAiBrowserDraft';

const props = defineProps<{
  visible: boolean;
  envList?: any[];
  initialSetting?: Record<string, any>;
  initialEnvironmentId?: number;
}>();

const emit = defineEmits<{
  (e: 'update:visible', value: boolean): void;
  (e: 'confirm', payload: { sceneSetting: Record<string, any>; environmentId?: number }): void;
}>();

const {message} = App.useApp();

const buildInitForm = () => {
  const defaults = defaultDraftSceneSetting();
  const raw: Record<string, any> = props.initialSetting || {};
  const rawEnv = raw.apiSceneConfig?.environmentId;
  return {
    envId: (rawEnv !== undefined && rawEnv !== null ? rawEnv : props.initialEnvironmentId) as number | undefined,
    sceneBrowserConfig: {...defaults.sceneBrowserConfig, ...(raw.sceneBrowserConfig || {})},
    setting: {...defaults.setting, ...(raw.setting || {})},
  };
};

const form = reactive<any>(buildInitForm());

watch(() => props.visible, (v) => {
  if (!v) return;
  const init = buildInitForm();
  form.envId = init.envId;
  form.sceneBrowserConfig = init.sceneBrowserConfig;
  form.setting = init.setting;
});

const onOk = () => {
  const bc = form.sceneBrowserConfig || {};
  const st = form.setting || {};
  if (!bc.browserType || !bc.runningType || !bc.windowMode || !bc.deviceType) {
    message.warning('请完整选择浏览器运行配置');
    return;
  }
  if (bc.windowMode === 'CUSTOMSIZE' && (!bc.windowSize || !String(bc.windowSize).trim())) {
    message.warning('请输入自定义窗口尺寸（如 1440x900）');
    return;
  }
  if (st.timeout == null || st.preExecuteWaitingTime == null || st.waitingTimeAfterExecution == null) {
    message.warning('请完整填写超时与等待时间');
    return;
  }
  const sceneSetting: Record<string, any> = {
    sceneBrowserConfig: {...bc},
    setting: {...st, isSetting: 1},
    apiSceneConfig: {
      environmentId: form.envId !== undefined ? form.envId : null,
    },
  };
  emit('confirm', {sceneSetting, environmentId: form.envId !== undefined ? form.envId : undefined});
  emit('update:visible', false);
};
</script>
