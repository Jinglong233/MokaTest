<template>
  <Modal width="900px" v-model:open="visible" :footer="null" @cancel="emit('closeDialog')">
    <Tabs tab-placement="start" :default-active-key="1"
          :styles="{ body: { height: 'calc(min(800px, calc(100vh - 360px)) + 93px)' } }">
      <TabPane :key="1" :tab="$t('scene.func.tabCommon')">
        <Alert style="margin-bottom: 5px" :message="$t('scene.func.copyTip')" />
        <Table :columns="columns" :scroll="{ x: 0, y: 'min(800px, calc(100vh - 360px))' }" :data-source="data" :pagination="false">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'mark'">
              <span style="color: var(--ant-color-primary); padding: 2px 6px; border-radius: 4px; cursor: pointer;"
                    @click="copyToClipboard(extractTemplateFunction(record.mark).function)"
              >
              {{ extractTemplateFunction(record.mark).function }}
              </span>
            {{ extractTemplateFunction(record.mark).content }}
            </template>
          </template>
        </Table>
      </TabPane>
      <TabPane :key="2" :tab="$t('scene.func.tabCustom')">
        <Alert style="margin-bottom: 5px" :message="$t('scene.func.customTip')" />
        <Table :columns="customColumns" :scroll="{ x: 0, y: 'min(800px, calc(100vh - 360px))' }" :data-source="customFunctionList" :pagination="false" :loading="customLoading">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'call'">
              <span style="color: var(--ant-color-warning-text); background: var(--ant-color-warning-bg); border: 1px solid var(--ant-color-warning-border); padding: 2px 6px; border-radius: 4px; cursor: pointer; font-family: monospace;"
                    @click="copyToClipboard(buildCustomDisplay(record))"
              >
                {{ buildCustomDisplay(record) }}
              </span>
            </template>
          </template>
          <template #emptyText>
            <Empty :description="$t('scene.func.customEmpty')"/>
          </template>
        </Table>
      </TabPane>
      <TabPane :key="3" :tab="$t('scene.func.tabOther')" :disabled="true">
      </TabPane>
    </Tabs>
  </Modal>
</template>

<script setup lang="ts">

import {computed, ref, watch} from "vue";
import {useI18n} from 'vue-i18n';
import {Alert, App, Empty, Modal, TabPane, Table, Tabs} from 'antdv-next';
import {getCustomFunctionList} from "@/api/MyApi/customFunction";
import {CustomFunction} from "@/types/domain/api/CustomFunction";
import useProjectStore from "@/store/modules/project";

const projectStore = useProjectStore();
const { t } = useI18n();
const { message } = App.useApp();

const props = defineProps({
  visible: {
    type: Boolean,
    default: false,
  }
});

const visible = ref<Boolean>(<Boolean>props.visible);

// ==================== 自定义函数 ====================

const customColumns = computed(() => [
  {
    title: t('scene.func.colCall'),
    key: 'call',
    width: 260
  },
  {
    title: t('scene.func.colName'),
    dataIndex: 'funcName',
    width: 140
  },
  {
    title: t('scene.func.colDesc'),
    dataIndex: 'description',
    ellipsis: true,
  },
]);

const customFunctionList = ref<CustomFunction[]>([]);
const customLoading = ref(false);

/** 显示/复制统一用 fn.名称(参数...) 形式：文本字段失焦自动转底层存储，脚本里原生可用 */
const buildCustomDisplay = (fn: CustomFunction) =>
    `fn.${fn.funcName}(${fn.funcParams || ''})`;

const loadCustomFunctions = async () => {
  const projectId = projectStore.getProjectId;
  if (!projectId) {
    customFunctionList.value = [];
    return;
  }
  customLoading.value = true;
  try {
    const res = await getCustomFunctionList(Number(projectId));
    customFunctionList.value = res.data || [];
  } catch (e) {
    customFunctionList.value = [];
  } finally {
    customLoading.value = false;
  }
};

const columns = computed(() => [
  {
    title: t('scene.func.colFunction'),
    dataIndex: 'function',
    width: 200
  },
  {
    title: t('scene.func.colName'),
    dataIndex: 'name',
    width: 150
  },
  {
    title: t('scene.func.colMark'),
    dataIndex: 'mark',
    ellipsis: true,
    key: 'mark'
  },
]);

const data = computed(() => [
  {
    function: 'md5(string)',
    name: t('scene.func.md5Name'),
    mark: t('scene.func.md5Mark'),
  },
  {
    function: 'SHA256(string)',
    name: t('scene.func.sha256Name'),
    mark: t('scene.func.sha256Mark'),
  },
  {
    function: 'SHA512(string)',
    name: t('scene.func.sha512Name'),
    mark: t('scene.func.sha512Mark'),
  },
  {
    function: 'IdCard(isEighteen, address, birthday, sex)',
    name: t('scene.func.idCardName'),
    mark: t('scene.func.idCardMark'),
  },
  {
    function: 'RandomIdCard()',
    name: t('scene.func.randomIdCardName'),
    mark: t('scene.func.randomIdCardMark'),
  },
  {
    function: 'VerifyIdCard(cardId, strict)',
    name: t('scene.func.verifyIdCardName'),
    mark: t('scene.func.verifyIdCardMark'),
  },
  {
    function: '{{__VerifyIdCard(231231, true)}}, 结果: false',
    name: t('scene.func.toStringLuName'),
    mark: t('scene.func.toStringLuMark'),
  }, {
    function: 'RandomInt(start, end)',
    name: t('scene.func.randomIntName'),
    mark: t('scene.func.randomIntMark'),
  },
  {
    function: 'RandomFloat0()',
    name: t('scene.func.randomFloatName'),
    mark: t('scene.func.randomFloatMark'),
  },
  {
    function: 'RandomString(int length,int type)',
    name: t('scene.func.randomStringName'),
    mark: t('scene.func.randomStringMark'),
  },
  {
    function: 'Uuid()',
    name: t('scene.func.uuidName'),
    mark: t('scene.func.uuidMark'),
  },
  {
    function: 'ToTimeStamp(option)',
    name: t('scene.func.timestampName'),
    mark: t('scene.func.timestampMark'),
  },
  {
    function: 'ToStandardTime(options int)',
    name: t('scene.func.standardTimeName'),
    mark: t('scene.func.standardTimeMark'),
  }].map((row, index) => ({ ...row, key: String(index) })));

const emit = defineEmits(['closeDialog']);


// 提取函数
const extractTemplateFunction = (str: string) => {
  const pattern = /(\{\{__[^{}]+__\}\})(.*)/;

  const match = str.match(pattern);
  if (match) {
    return {
      function: match[1], // 第一部分：{{__函数__}}
      content: match[2],  // 第二部分：后面的内容
      fullMatch: match[0]
    };
  }
  return null;
}

// 复制函数
const copyToClipboard = async (fun: string) => {
  try {
    await navigator.clipboard.writeText(fun);
    message.success({ content: t('scene.common.copySuccess'), duration: 1 });
  } catch {
    // 非安全上下文（http 内网）降级：隐藏 textarea + execCommand
    const input = document.createElement('textarea');
    input.value = fun;
    input.style.position = 'fixed';
    input.style.opacity = '0';
    document.body.appendChild(input);
    input.select();
    const ok = document.execCommand('copy');
    document.body.removeChild(input);
    if (ok) {
      message.success({ content: t('scene.common.copySuccess'), duration: 1 });
    } else {
      message.error({ content: t('scene.common.copyFailed'), duration: 1 });
    }
  }
}

watch((() => props.visible), (newValue) => {
  visible.value = newValue;
  if (newValue) {
    loadCustomFunctions();
  }
}, {deep: true})

</script>

<style scoped>

</style>