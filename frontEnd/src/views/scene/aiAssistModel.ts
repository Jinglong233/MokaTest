/**
 * 场景调试页「AI 诊断与修复」统一卡片模型的纯函数聚合逻辑。
 * 合并三类 WebSocket 消息（HEAL_SUGGESTED / HEAL_PATCH_RESULT / TRIAGE_RESULT），按 stepId 聚合为一张步骤卡。
 * 不依赖 Vue 或 i18n，方便独立单元测试与复用。
 */

export type CardLifecycle = 'pending' | 'applied' | 'ignored';
export type HealScope = 'CURRENT_STEP' | 'LIBRARY';
export type AssistFilter = 'all' | 'pending' | 'done' | 'ignored';

export interface AiInsightCard {
  key: string;
  stepId: number | null;
  stepName: string;
  category: string;
  diagnosis: string;
  triageDetail: string;
  hasFixProposal: boolean;
  suggestionId?: string;
  targetType?: string;
  locatorSource?: string;
  elementId?: number | null;
  elementName?: string;
  oldType?: string;
  oldValue?: string;
  newType?: string;
  newValue?: string;
  oldChain?: any[];
  newChain?: any[];
  healResultStatus?: string;
  stepStatus?: string;
  scope: HealScope;
  scopeUsed?: string;
  patchKind?: string;
  verifyStatus?: string;
  verifyError?: string;
  verifyNote?: string;
  boundaryAfterStepId?: number | null;
  updateTargetLocator?: boolean;
  insertedSteps?: any[];
  patchLocatorItems?: any[];
  patchItemKey?: string;
  traceFileId?: string;
  bugDraft?: any;
  bugCreated?: boolean;
  bugId?: number | string;
  status: CardLifecycle;
  applying: boolean;
}

const asStepId = (v: any): number | null => {
  if (v == null || v === '') return null;
  const n = Number(v);
  return Number.isFinite(n) ? n : null;
};

const keyOf = (stepId: number | null, suggestionId?: string): string =>
  suggestionId ? `sid:${suggestionId}` : `triage:${stepId ?? 'none'}`;

export function createEmptyInsightCard(stepId: number | null, stepName: string, category = 'LOCATOR'): AiInsightCard {
  return {
    key: keyOf(stepId, undefined),
    stepId,
    stepName: stepName || (stepId != null ? `#${stepId}` : ''),
    category,
    diagnosis: '',
    triageDetail: '',
    hasFixProposal: false,
    scope: 'CURRENT_STEP',
    status: 'pending',
    applying: false,
    oldChain: [],
    newChain: [],
  };
}

/**
 * 合并 HEAL_SUGGESTED：每张卡对应唯一 suggestionId。
 * 同一 stepId 的不同修复建议各自独立成卡，不互相覆盖 suggestionId，确保点哪条就只采纳哪条。
 */
export function upsertHealSuggested(cards: AiInsightCard[], msg: any): AiInsightCard[] {
  if (!msg || !msg.suggestionId) return cards;
  const stepId = asStepId(msg.stepId);
  let idx = cards.findIndex(c => c.suggestionId === msg.suggestionId);
  if (idx < 0 && stepId != null) {
    idx = cards.findIndex(c => !c.hasFixProposal && !c.suggestionId && c.stepId === stepId);
  }
  const existing = idx >= 0 ? cards[idx] : undefined;
  const reusingPlaceholder = existing != null && !existing.hasFixProposal;
  const base = existing || createEmptyInsightCard(stepId, msg.stepName || '', 'LOCATOR');
  const lifecycle: CardLifecycle = !existing || reusingPlaceholder ? 'pending' : existing.status;

  const isPatch = msg.patchKind === 'IFRAME';
  const merged: AiInsightCard = {
    ...base,
    key: keyOf(stepId ?? base.stepId, msg.suggestionId),
    stepId: stepId ?? base.stepId,
    stepName: msg.stepName || base.stepName,
    category: base.category && base.category !== 'LOCATOR' ? base.category : (msg.category || 'LOCATOR'),
    diagnosis: msg.diagnosis || base.diagnosis || '',
    hasFixProposal: true,
    suggestionId: msg.suggestionId,
    targetType: msg.targetType || base.targetType || 'ACTION_ELEMENT',
    locatorSource: msg.locatorSource || base.locatorSource,
    elementId: msg.elementId != null ? Number(msg.elementId) : base.elementId,
    elementName: msg.elementName || base.elementName,
    oldType: msg.oldType || base.oldType,
    oldValue: msg.oldValue ?? base.oldValue,
    newType: msg.newType || base.newType,
    newValue: msg.newValue ?? base.newValue,
    oldChain: Array.isArray(msg.oldChain) ? msg.oldChain : base.oldChain,
    newChain: Array.isArray(msg.newChain) && msg.newChain.length ? msg.newChain : base.newChain,
    healResultStatus: msg.healResultStatus || base.healResultStatus,
    stepStatus: msg.stepStatus || base.stepStatus,
    scope: isPatch ? 'CURRENT_STEP' : base.scope,
    scopeUsed: reusingPlaceholder ? undefined : base.scopeUsed,
    patchKind: isPatch ? 'IFRAME' : undefined,
    verifyStatus: isPatch ? (msg.verifyStatus || base.verifyStatus || 'VERIFYING') : undefined,
    verifyError: isPatch ? (msg.verifyError || '') : '',
    verifyNote: isPatch ? (msg.verifyNote ?? base.verifyNote ?? '') : '',
    boundaryAfterStepId: isPatch
      ? (msg.boundaryAfterStepId !== undefined ? asStepId(msg.boundaryAfterStepId) : (base.boundaryAfterStepId ?? null))
      : undefined,
    updateTargetLocator: isPatch
      ? (msg.updateTargetLocator !== undefined ? msg.updateTargetLocator !== false : base.updateTargetLocator !== false)
      : undefined,
    insertedSteps: isPatch ? (msg.insertedSteps || base.insertedSteps) : undefined,
    patchLocatorItems: isPatch ? (msg.patchLocatorItems || base.patchLocatorItems || []) : undefined,
    traceFileId: isPatch ? (msg.traceFileId || base.traceFileId) : undefined,
    status: lifecycle,
    applying: existing && !reusingPlaceholder ? existing.applying : false,
  };

  const next = cards.slice();
  if (idx >= 0) next[idx] = merged;
  else next.push(merged);
  return next;
}

/** 合并 TRIAGE_RESULT：已有修复卡时并入诊断信息，不重复建卡，也不覆盖本地已处理状态。 */
export function upsertTriageResult(cards: AiInsightCard[], msg: any): AiInsightCard[] {
  if (!msg) return cards;
  const stepId = asStepId(msg.stepId);
  let idx = cards.findIndex(c => !c.hasFixProposal && !c.suggestionId && c.stepId === stepId);
  if (idx < 0) idx = cards.findIndex(c => c.stepId === stepId && c.status === 'pending');
  const category = msg.category || 'LOCATOR';
  if (idx >= 0) {
    const existing = cards[idx];
    const updated: AiInsightCard = existing.hasFixProposal
      ? {
          ...existing,
          category: existing.category || category,
          triageDetail: msg.detail || existing.triageDetail,
          bugDraft: msg.bugDraft || existing.bugDraft,
        }
      : {
          ...existing,
          category,
          diagnosis: msg.detail || existing.diagnosis,
          triageDetail: msg.detail || existing.triageDetail,
          bugDraft: msg.bugDraft || existing.bugDraft,
        };
    const next = cards.slice();
    next[idx] = updated;
    return next;
  }

  const created = createEmptyInsightCard(stepId, msg.stepName || '', category);
  created.diagnosis = msg.detail || '';
  created.triageDetail = msg.detail || '';
  created.bugDraft = msg.bugDraft;
  return [...cards, created];
}

export function applyPatchResult(cards: AiInsightCard[], msg: any): AiInsightCard[] {
  if (!msg || !msg.suggestionId) return cards;
  const idx = cards.findIndex(c => c.suggestionId === msg.suggestionId);
  if (idx < 0) return cards;
  const updated: AiInsightCard = {
    ...cards[idx],
    verifyStatus: msg.verifyStatus || cards[idx].verifyStatus,
    verifyError: msg.verifyError || '',
    verifyNote: msg.verifyNote !== undefined ? (msg.verifyNote || '') : cards[idx].verifyNote,
    boundaryAfterStepId: Object.prototype.hasOwnProperty.call(msg, 'boundaryAfterStepId')
      ? asStepId(msg.boundaryAfterStepId) : cards[idx].boundaryAfterStepId,
    updateTargetLocator: msg.updateTargetLocator !== undefined
      ? msg.updateTargetLocator !== false : cards[idx].updateTargetLocator,
    newType: msg.newType || cards[idx].newType,
    newValue: msg.newValue ?? cards[idx].newValue,
    insertedSteps: Array.isArray(msg.insertedSteps) ? msg.insertedSteps : cards[idx].insertedSteps,
    patchLocatorItems: Array.isArray(msg.patchLocatorItems) ? msg.patchLocatorItems : cards[idx].patchLocatorItems,
    status: msg.status === 'APPLIED' ? 'applied' : msg.status === 'IGNORED' ? 'ignored' : cards[idx].status,
    traceFileId: msg.traceFileId || cards[idx].traceFileId,
  };
  const next = cards.slice();
  next[idx] = updated;
  return next;
}

export function setCardScope(cards: AiInsightCard[], cardKey: string, scope: HealScope): AiInsightCard[] {
  return cards.map(c => (c.key === cardKey ? {...c, scope: c.patchKind === 'IFRAME' ? 'CURRENT_STEP' : scope} : c));
}

export function setCardApplying(cards: AiInsightCard[], suggestionId: string, applying: boolean): AiInsightCard[] {
  return cards.map(c => (c.suggestionId === suggestionId ? {...c, applying} : c));
}

export function markCardApplied(cards: AiInsightCard[], suggestionId: string, scope: HealScope): AiInsightCard[] {
  return cards.map(c => (c.suggestionId === suggestionId ? {...c, status: 'applied', scopeUsed: scope, applying: false} : c));
}

export function markCardRestored(cards: AiInsightCard[], suggestionId: string): AiInsightCard[] {
  return cards.map(c => (c.suggestionId === suggestionId
    ? {...c, status: 'pending', scope: 'CURRENT_STEP', scopeUsed: undefined, applying: false}
    : c));
}

export function setCardIgnored(cards: AiInsightCard[], cardKey: string, ignored: boolean): AiInsightCard[] {
  return cards.map(c => (c.key === cardKey
    ? {...c, status: ignored ? 'ignored' : 'pending'}
    : c));
}

export function markBugCreated(cards: AiInsightCard[], cardKey: string, bugId?: number | string): AiInsightCard[] {
  return cards.map(c => (c.key === cardKey
    ? {...c, bugCreated: true, bugId, status: 'applied'}
    : c));
}

export function isFramePatchCard(card: AiInsightCard): boolean {
  return card.patchKind === 'IFRAME';
}

export function canApplyFix(card: AiInsightCard): boolean {
  if (card.status !== 'pending' || !card.hasFixProposal || !card.suggestionId || card.applying) return false;
  if (isFramePatchCard(card)) return card.verifyStatus === 'VERIFIED';
  return true;
}

/** 当前可立即采纳的待处理修复建议（与步骤卡上「采纳」按钮的可点击口径一致，供「全部采纳」使用） */
export function getAdoptablePendingCards(cards: AiInsightCard[]): AiInsightCard[] {
  return (cards || []).filter(c => {
    if (c.status !== 'pending' || !c.hasFixProposal || !c.suggestionId || c.applying) return false;
    if (c.patchItemKey) return false;
    if (isFramePatchCard(c)) {
      return c.verifyStatus === 'VERIFIED' || c.healResultStatus === 'FRAME_PATCH_RUNTIME_APPLIED';
    }
    return true;
  });
}

/**
 * 把补丁中属于各真实步骤的内层定位修改拆成独立的视图卡（每张卡带 patchItemKey），
 * 使这些步骤行上的「采纳/忽略」只作用于它自己这一步的定位修改，而不是整组补丁。
 */
export function buildPatchLocatorViewCards(cards: AiInsightCard[]): AiInsightCard[] {
  const out: AiInsightCard[] = [];
  for (const base of cards || []) {
    if (!base || base.status !== 'pending' || base.patchKind !== 'IFRAME' || !base.suggestionId) continue;
    if (!Array.isArray(base.patchLocatorItems)) continue;
    for (const item of base.patchLocatorItems) {
      if (!item || !item.itemKey || item.stepId == null) continue;
      out.push({
        ...base,
        key: 'ploc:' + item.itemKey,
        stepId: Number(item.stepId),
        stepName: item.stepName || base.stepName,
        category: 'LOCATOR',
        hasFixProposal: true,
        patchKind: undefined,
        verifyStatus: undefined,
        patchItemKey: String(item.itemKey),
        oldType: item.oldType || base.oldType,
        oldValue: item.oldValue != null ? item.oldValue : base.oldValue,
        newType: item.newType || base.newType,
        newValue: item.newValue != null ? item.newValue : base.newValue,
        scope: 'CURRENT_STEP',
        scopeUsed: undefined,
        elementId: undefined,
        status: 'pending',
      });
    }
  }
  return out;
}

export function countInsertedTempSteps(card: AiInsightCard): number {
  if (!Array.isArray(card.insertedSteps)) return 0;
  return card.insertedSteps.filter((s: any) => s && s.inserted !== false && s.phase !== 'TARGET').length;
}

const deepCopySimple = (v: any): any => (v == null ? v : JSON.parse(JSON.stringify(v)));

const fallbackTempDetail = (item: any) => {
  if (item?.phase === 'EXIT' || item?.phase === 'RESTORE_EXIT') {
    return {stepType: 'IFRAME', switchIframeType: 'EXIT'};
  }
  return {
    stepType: 'IFRAME',
    switchIframeType: 'ELEMENT',
    element: {
      locatorSource: 'CUSTOM',
      customLocator: {locatorType: 'CSS', locatorValue: 'iframe'},
    },
  };
};

/**
 * 在步骤树「展示副本」上围绕目标步骤插入未入库的 AI 临时 IFRAME 步骤：
 * - 不修改传入的源节点对象，也不改动已有步骤的 stepDetail；
 * - 临时节点使用确定性的负数 id、aiTemp 标记，并禁用勾选与拖拽；
 * - 采纳后由后端真实步骤替换并重新拉取列表，临时节点自然消失。
 */
export function buildAiPreviewTree(sourceNodes: any[], cards: AiInsightCard[]): any[] {
  if (!Array.isArray(sourceNodes)) return [];
  const patches = (cards || []).filter(c =>
    c.patchKind === 'IFRAME' && c.status === 'pending' && !!c.suggestionId && c.stepId != null
  );
  if (patches.length === 0) return sourceNodes;

  const cloneStructure = (n: any): any => ({
    ...n,
    children: Array.isArray(n.children) ? n.children.map(cloneStructure) : n.children,
  });
  const root = sourceNodes.map(cloneStructure);

  const locate = (list: any[], id: number): {list: any[]; index: number; node: any} | null => {
    for (let i = 0; i < list.length; i++) {
      const item = list[i];
      if (Number(item.id) === Number(id)) return {list, index: i, node: item};
      if (Array.isArray(item.children)) {
        const hit = locate(item.children, id);
        if (hit) return hit;
      }
    }
    return null;
  };

  interface PendingInsert { list: any[]; index: number; seq: number; nodes: any[]; }
  const inserts: PendingInsert[] = [];
  let seqCounter = 0;

  for (const card of patches) {
    const hit = locate(root, Number(card.stepId));
    if (!hit) continue;
    const previewItems = Array.isArray(card.insertedSteps)
      ? card.insertedSteps.filter((s: any) => s && s.inserted !== false && s.phase !== 'TARGET')
      : [];

    const buildTempNode = (item: any): any => ({
      id: item.tempStepId != null ? Number(item.tempStepId) : 0,
      parentId: hit.node.parentId ?? 0,
      orderIndex: 0,
      stepType: item.stepType || 'IFRAME',
      stepName: item.stepName || item.summary || 'AI iframe 步骤',
      isDisable: 0,
      children: [],
      stepDetail: item.stepDetail ? deepCopySimple(item.stepDetail) : fallbackTempDetail(item),
      aiTemp: true,
      aiGroupId: card.suggestionId,
      aiItemKey: item.itemKey || '',
      aiPhase: item.phase || 'INSERT',
      disableCheckbox: true,
      disableDrag: true,
    });

    const anchoredItems = previewItems.filter((s: any) => s.beforeStepId !== undefined && s.beforeStepId !== null);
    const legacyItems = previewItems.filter((s: any) => s.beforeStepId === undefined || s.beforeStepId === null);

    if (legacyItems.length) {
      const preItems = legacyItems.filter((s: any) => !String(s.phase || '').startsWith('RESTORE_'));
      const postItems = legacyItems.filter((s: any) => String(s.phase || '').startsWith('RESTORE_'));
      const preNodes = preItems.map(buildTempNode);
      const postNodes = postItems.map(buildTempNode);
      if (preNodes.length) inserts.push({list: hit.list, index: hit.index, seq: seqCounter++, nodes: preNodes});
      const boundaryIdx = card.boundaryAfterStepId != null
        ? hit.list.findIndex((n: any) => Number(n.id) === Number(card.boundaryAfterStepId))
        : -1;
      const insertAfterIdx = boundaryIdx > hit.index ? boundaryIdx : hit.index;
      if (postNodes.length) {
        inserts.push({list: hit.list, index: insertAfterIdx + 1, seq: seqCounter++, nodes: postNodes});
      }
    }

    if (anchoredItems.length) {
      const groups = new Map<number, any[]>();
      for (const item of anchoredItems) {
        const key = Number(item.beforeStepId);
        if (!groups.has(key)) groups.set(key, []);
        groups.get(key)!.push(item);
      }
      for (const [beforeId, items] of groups.entries()) {
        const nodes = items.map(buildTempNode);
        if (!nodes.length) continue;
        if (beforeId === 0) {
          inserts.push({list: hit.list, index: hit.list.length, seq: seqCounter++, nodes});
          continue;
        }
        const loc = locate(root, beforeId);
        if (loc) inserts.push({list: loc.list, index: loc.index, seq: seqCounter++, nodes});
        else inserts.push({list: hit.list, index: hit.list.length, seq: seqCounter++, nodes});
      }
    }
  }

  const listOrder = new Map<any[], number>();
  inserts.forEach(ins => {
    if (!listOrder.has(ins.list)) listOrder.set(ins.list, listOrder.size);
  });
  inserts.slice()
    .sort((a, b) => {
      const la = listOrder.get(a.list)!;
      const lb = listOrder.get(b.list)!;
      if (la !== lb) return la - lb;
      if (a.index !== b.index) return b.index - a.index;
      return b.seq - a.seq;
    })
    .forEach(ins => ins.list.splice(ins.index, 0, ...ins.nodes));

  const reindex = (list: any[]) => {
    list.forEach((n, i) => {
      n.orderIndex = i + 1;
      if (Array.isArray(n.children)) reindex(n.children);
    });
  };
  reindex(root);

  let seq = 1;
  const assignIds = (list: any[], parentId: number) => {
    for (const n of list) {
      if (n.aiTemp && (n.id == null || Number(n.id) === 0)) {
        n.id = -900000 - seq++;
      }
      n.parentId = parentId;
      if (Array.isArray(n.children) && n.children.length) {
        assignIds(n.children, Number(n.id));
      }
    }
  };
  assignIds(root, 0);
  return root;
}
