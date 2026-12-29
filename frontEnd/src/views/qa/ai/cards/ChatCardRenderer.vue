<template>
  <CasegenEntryCard
    v-if="msg.cardType === 'casegen-entry' || msg.cardType === 'casegen-workflow' || msg.cardType === 'req-confirm' || msg.cardType === 'test-points' || msg.cardType === 'gen-progress' || msg.cardType === 'adopt-workspace' || msg.cardType === 'adopt-result'"
    :data="msg.data" :disabled="disabled" />
  <RequirementResultsCard
    v-else-if="msg.cardType === 'requirement-results'"
    :data="msg.data" :disabled="disabled"
    @preview="(req) => emit('event', { cardType: 'requirement-results', action: 'preview', requirement: req })" />
  <ReviewEntryCard
    v-else-if="msg.cardType === 'review-entry'"
    :data="msg.data" :disabled="disabled" />
  <RequirementPickCard
    v-else-if="msg.cardType === 'requirement-pick'"
    :data="msg.data" :disabled="disabled"
    @select="(req) => emit('event', { cardType: 'requirement-pick', requirement: req })" />
  <ApiCandidateCard
    v-else-if="msg.cardType === 'api-candidates'"
    :data="msg.data" :disabled="disabled"
    @select="(api) => emit('event', { cardType: 'api-candidates', api })" />
  <CaseDraftConfirmCard
    v-else-if="msg.cardType === 'case-draft'"
    :data="msg.data" :disabled="disabled"
    @saved="(data) => emit('event', { cardType: 'case-draft', action: 'saved', data })" />
  <A2uiCard
    v-else-if="msg.cardType === 'a2ui'"
    :data="msg.data" :disabled="disabled"
    @event="(e) => emit('event', { ...e, cardType: 'a2ui' })" />
  <BrowserExploreRequestCard
    v-else-if="msg.cardType === 'browser-explore-request'"
    :data="msg.data" :disabled="disabled" />
  <BrowserExploreCard
    v-else-if="msg.cardType === 'browser-explore'"
    :data="msg.data" :disabled="disabled" :editing="!!msg._editing"
    @preview="() => emit('event', { cardType: 'browser-explore', action: 'preview' })" />
  <XComponentsShowcaseCard
    v-else-if="msg.cardType === 'x-showcase'"
    :data="msg.data" />
</template>

<script lang="ts">
export default { name: 'ChatCardRenderer' };
</script>

<script setup lang="ts">
import { defineAsyncComponent } from 'vue';
import CasegenEntryCard from './CasegenEntryCard.vue';
import ReviewEntryCard from './ReviewEntryCard.vue';
import RequirementPickCard from './RequirementPickCard.vue';
import RequirementResultsCard from './RequirementResultsCard.vue';
import ApiCandidateCard from '../ApiCandidateCard.vue';
import CaseDraftConfirmCard from '../CaseDraftConfirmCard.vue';
import A2uiCard from './A2uiCard.vue';
import BrowserExploreCard from './BrowserExploreCard.vue';
import BrowserExploreRequestCard from './BrowserExploreRequestCard.vue';

const XComponentsShowcaseCard = defineAsyncComponent(() => import('./XComponentsShowcaseCard.vue'));

defineProps<{
  msg: any;
  disabled?: boolean;
}>();

const emit = defineEmits<{
  event: [payload: any];
}>();
</script>
