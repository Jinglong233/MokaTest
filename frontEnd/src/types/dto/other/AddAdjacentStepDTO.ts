import {TestStep} from "@/types/domain/TestStep";

export class AddAdjacentStepDTO {
    targetStepId: string | number = '';
    addStep: TestStep = null;

    /**
     * 是否是子步骤
     */
    isChildren: boolean = false;
}