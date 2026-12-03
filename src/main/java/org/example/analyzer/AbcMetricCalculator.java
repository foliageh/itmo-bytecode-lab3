package org.example.analyzer;

import org.example.model.AbcMetrics;

import java.lang.classfile.ClassModel;
import java.lang.classfile.CodeElement;
import java.lang.classfile.CodeModel;
import java.lang.classfile.MethodModel;
import java.lang.classfile.Opcode;
import java.lang.classfile.instruction.BranchInstruction;
import java.lang.classfile.instruction.InvokeDynamicInstruction;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.classfile.instruction.LookupSwitchInstruction;
import java.lang.classfile.instruction.StoreInstruction;
import java.lang.classfile.instruction.TableSwitchInstruction;

/**
 * Computes the ABC metric for a {@link ClassModel} using the standard JDK Class-File API.
 *
 * <ul>
 *   <li><b>A (Assignments)</b>: local variable store instructions
 *       ({@code ISTORE}, {@code LSTORE}, {@code FSTORE}, {@code DSTORE}, {@code ASTORE}
 *       including shorthand {@code *_0..*_3} and wide {@code *_W} variants).
 *       {@code IINC} is intentionally excluded as specified by the assignment.</li>
 *   <li><b>B (Branches)</b>: method invocation instructions
 *       ({@code INVOKEVIRTUAL}, {@code INVOKESTATIC}, {@code INVOKESPECIAL},
 *       {@code INVOKEINTERFACE}, {@code INVOKEDYNAMIC}).</li>
 *   <li><b>C (Conditions)</b>: conditional branch instructions ({@code IF*}, {@code IFNULL},
 *       {@code IFNONNULL}) as well as {@code TABLESWITCH} and {@code LOOKUPSWITCH}
 *       (each switch counts as a single condition). Unconditional jumps ({@code GOTO},
 *       {@code GOTO_W}) are not counted.</li>
 * </ul>
 */
public class AbcMetricCalculator {

    public AbcMetrics calculateForClass(ClassModel classModel) {
        long assignments = 0;
        long branches = 0;
        long conditions = 0;

        for (MethodModel method : classModel.methods()) {
            if (method.code().isEmpty()) {
                continue;
            }
            AbcMetrics methodMetrics = calculateForCode(method.code().get());
            assignments += methodMetrics.assignments();
            branches += methodMetrics.branches();
            conditions += methodMetrics.conditions();
        }

        return AbcMetrics.of(assignments, branches, conditions);
    }

    public AbcMetrics calculateForCode(CodeModel codeModel) {
        long assignments = 0;
        long branches = 0;
        long conditions = 0;

        for (CodeElement element : codeModel) {
            switch (element) {
                case StoreInstruction _ -> assignments++;
                case InvokeInstruction _ -> branches++;
                case InvokeDynamicInstruction _ -> branches++;
                case BranchInstruction branch when isConditionalBranch(branch.opcode()) -> conditions++;
                case TableSwitchInstruction _ -> conditions++;
                case LookupSwitchInstruction _ -> conditions++;
                default -> {
                    // Other instructions (including IINC, GOTO, loads, arithmetic, etc.) are not part of ABC
                }
            }
        }

        return AbcMetrics.of(assignments, branches, conditions);
    }

    private static boolean isConditionalBranch(Opcode opcode) {
        return switch (opcode) {
            case IFEQ, IFNE, IFLT, IFGE, IFGT, IFLE,
                 IF_ICMPEQ, IF_ICMPNE, IF_ICMPLT, IF_ICMPGE, IF_ICMPGT, IF_ICMPLE,
                 IF_ACMPEQ, IF_ACMPNE,
                 IFNULL, IFNONNULL -> true;
            default -> false;
        };
    }
}
