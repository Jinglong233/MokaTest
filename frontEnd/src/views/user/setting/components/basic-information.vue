<template>
  <n-form
      ref="formRef"
      :model="formData"
      class="form"
      label-placement="left"
      :label-width="120"
  >
    <n-form-item
        path="email"
        label="邮箱"
        :rules="[
        {
          required: true,
          message: '请输入邮箱',
          trigger: ['input', 'blur'],
        },
        {
          pattern: /^[^\s@]+@[^\s@]+\.[^\s@]+$/,
          message: '邮箱格式不正确',
          trigger: ['input', 'blur'],
        },
      ]"
    >
      <n-input
          v-model:value="formData.email"
          placeholder="请输入邮箱地址"
      />
    </n-form-item>
    <n-form-item
        path="nickname"
        label="昵称"
        :rules="[
        {
          required: true,
          message: '请输入昵称',
          trigger: ['input', 'blur'],
        },
      ]"
    >
      <n-input
          v-model:value="formData.nickname"
          placeholder="请输入昵称"
      />
    </n-form-item>
    <n-form-item :show-label="false">
      <n-space>
        <n-button type="primary" :loading="saving" @click="validate">
          保存
        </n-button>
        <n-button @click="reset">
          重置
        </n-button>
      </n-space>
    </n-form-item>
  </n-form>
</template>

<script lang="ts" setup>
import { ref, watch } from 'vue';
import { updateUserInfo } from '@/api/MyApi/user';
import { Message } from '@/ui/compat/message';
import type { FormInst } from 'naive-ui';

const props = defineProps({
  userInfo: {
    type: Object,
    required: true
  }
});
const emits = defineEmits(['refreshUserInfo']);

// 本地表单数据
const formData = ref({ ...props.userInfo });

// 监听父组件传入的 userInfo 变化，同步到本地（例如刷新数据后）
watch(() => props.userInfo, (newVal) => {
  formData.value = { ...newVal };
}, { deep: true, immediate: true });

const formRef = ref<FormInst | null>(null);
const saving = ref(false);

const validate = async () => {
  try {
    await formRef.value?.validate();
  } catch {
    return;
  }
  saving.value = true;
  try {
    const updateRes: any = await updateUserInfo(formData.value);
    if (updateRes.code === 200) {
      Message.success('更新成功');
      // 通知父组件刷新数据（此时父组件会重新获取最新数据并重新传入 userInfo）
      emits('refreshUserInfo');
    } else {
      Message.error(updateRes.msg || '更新失败，请稍后重试');
    }
  } catch (e) {
    console.error(e);
    Message.error('更新失败，请检查网络后重试');
  } finally {
    saving.value = false;
  }
};

const reset = () => {
  // 重置为最初传入的数据（即 props.userInfo 的副本）
  formData.value = { ...props.userInfo };
};

</script>

<style scoped lang="less">
.form {
  width: 540px;
  margin: 0 auto;
}
</style>
