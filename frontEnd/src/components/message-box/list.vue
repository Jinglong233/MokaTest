<template>
  <div class="message-list">
    <div
      v-for="item in renderList"
      :key="item.id"
      class="message-item"
      :style="{ opacity: item.isRead ? 0.6 : 1 }"
    >
      <div class="item-wrap" @click="onItemClick(item)">
        <Avatar shape="circle" class="item-avatar">
          <icon-notification />
        </Avatar>
        <div class="item-body">
          <div class="item-head">
            <span class="item-title">{{ item.title }}</span>
            <Tag v-if="!item.isRead" color="red">未读</Tag>
            <Tag v-else>已读</Tag>
          </div>
          <div class="item-desc">{{ item.content }}</div>
          <Space :size="4" style="margin-top: 4px;">
            <Tag v-if="item.snapshot?.teamName" color="blue">{{ item.snapshot.teamName }}</Tag>
            <Tag v-if="item.snapshot?.projectName" color="green">{{ item.snapshot.projectName }}</Tag>
          </Space>
          <div class="time-text">{{ item.createTime }}</div>
        </div>
      </div>
    </div>
  </div>
</template>

<script lang="ts" setup>
  import { PropType } from 'vue';
  import { Avatar, Space, Tag } from 'antdv-next';
  import { MessageRecord, MessageListType } from '@/api/message';

  const props = defineProps({
    renderList: {
      type: Array as PropType<MessageListType>,
      required: true,
    },
  });

  const emit = defineEmits(['itemClick']);

  const onItemClick = (item: MessageRecord) => {
    emit('itemClick', [item]);
  };
</script>

<style scoped lang="less">
  .message-list {
    .message-item {
      min-height: 86px;
      border-bottom: 1px solid rgb(var(--gray-3));

      &:last-child {
        border-bottom: none;
      }
    }

    .item-wrap {
      display: flex;
      gap: 12px;
      padding: 12px 16px;
      cursor: pointer;
    }

    .item-avatar {
      flex-shrink: 0;
      color: rgb(var(--primary-6));
      background-color: rgb(var(--primary-1));
    }

    .item-body {
      flex: 1;
      min-width: 0;
    }

    .item-head {
      display: flex;
      align-items: center;
      gap: 8px;
      min-width: 0;
      margin-bottom: 4px;
    }

    // 团队/项目名较长时换行，避免撑破弹窗
    :deep(.ant-space) {
      flex-wrap: wrap;
    }

    .item-title {
      flex: 1;
      min-width: 0;
      font-weight: 500;
      color: var(--color-text-1);
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }

    .item-desc {
      color: var(--color-text-2);
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
      margin-bottom: 0;
    }

    .time-text {
      font-size: 12px;
      color: rgb(var(--gray-6));
    }
  }
</style>
