package app.xfeedcleanup.patches.x1252

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.util.getReference
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val BINDING = "Lapp/xfeedcleanup/extension/x1252/StrictListsOnlyX1252;"
private const val LIST = "Ljava/util/List;"
private const val INDEX_SELECTION = "Ljava/util/List;ILjava/util/List;"
private const val PAGES_CONSTRUCTOR = "Ljava/util/List;I"
private const val OBJ = "Ljava/lang/Object;"
private const val COMPOSER = "Landroidx/compose/runtime/Composer;"
private const val COMPOSER_IMPL = "Landroidx/compose/runtime/r0;"
private const val CHILD_PAGES = "Lcom/arkivanov/decompose/router/pages/a;"
private const val PAGE_STATE = "Lcom/arkivanov/decompose/router/pages/h;"
private const val HOME_CONTROLLER = "Lcom/x/home/tabbed/r;"
private const val SCREEN = "Lcom/x/home/tabbed/a;"
private const val NAV_LAMBDA = "Lcom/x/decompose/utils/f;"
private const val PINS_FLAG = "hometimeline_pinned_tabs_special_effects_enabled"
private const val TEXT_NOTICE = "Lcom/x/home/foryou/j;->d(Ljava/lang/String;$COMPOSER" + "I)V"

private fun Instruction?.isInvoke(signature: String) =
    this?.getReference<MethodReference>()?.toString() == signature

private fun Instruction?.hasField(signature: String) =
    this?.getReference<FieldReference>()?.toString() == signature

private fun Instruction?.hasType(type: String) =
    this?.getReference<TypeReference>()?.type == type

private fun List<Instruction>.one(label: String, predicate: (Int) -> Boolean): Int =
    indices.filter(predicate).singleOrNull()
        ?: throw PatchException("Strict lists only: expected one $label in the verified X Home layout")

private fun verify(condition: Boolean, label: String) {
    if (!condition) throw PatchException("Strict lists only: unverified $label; no fallback patch")
}

/**
 * Strictly positive list selection, not a denylist of current Home layouts.
 * The controller can keep an internal startup/empty page invariant, while the scoped Compose
 * guard substitutes the notice before either a tab strip or its non-list content is mounted.
 */
@Suppress("unused")
val strictListsOnlyPatch = bytecodePatch(
    name = "Strict lists only",
    description = "Show only pinned Lists on Home, including during startup. Disable Ahmed's Customize timeline top bar.",
) {
    compatibleWith(X1252_COMPATIBILITY)
    dependsOn(x1252UiExtensionPatch)

    execute {
        val updates = mutableClassDefBy(classDefBy { it.type == "Lcom/x/explore/s;" })
            .methods.singleOrNull {
                it.name == "invokeSuspend" && it.parameterTypes.map(CharSequence::toString) == listOf(OBJ) &&
                        it.returnType == OBJ && it.instructions.any { i ->
                    i.getReference<StringReference>()?.string == PINS_FLAG
                }
            } ?: throw PatchException("Strict lists only: pinned Home producer not found")
        val updateCode = updates.instructions.toList()
        val rawCast = updateCode.one("pinned Triple list cast") { i ->
            updateCode[i].opcode == Opcode.CHECK_CAST && updateCode[i].hasType(LIST) &&
                    updateCode.getOrNull(i - 1).hasField("Lkotlin/Triple;->a:$OBJ") &&
                    updateCode.getOrNull(i + 1).hasField("Lkotlin/Triple;->b:$OBJ")
        }
        val rawReg = (updateCode[rawCast] as OneRegisterInstruction).registerA
        val replaceCtor = updateCode.one("Home pages publication") { i ->
            updateCode[i].opcode == Opcode.INVOKE_DIRECT &&
                    updateCode[i].isInvoke("$NAV_LAMBDA-><init>($LIST" + "B)V") &&
                    updateCode.getOrNull(i - 1)?.opcode == Opcode.NEW_INSTANCE &&
                    updateCode.getOrNull(i - 1).hasType(NAV_LAMBDA) &&
                    updateCode.getOrNull(i + 1).isInvoke(
                        "Lcom/facebook/soloader/nativeloader/a;->M(Landroidx/media3/exoplayer/hls/c;Lkotlin/jvm/functions/Function1;)V",
                    ) &&
                    updateCode.getOrNull(i + 2).isInvoke("$HOME_CONTROLLER->O($LIST)V")
        }
        val publishReg = (updateCode[replaceCtor] as FiveRegisterInstruction).registerD
        verify((updateCode[replaceCtor + 2] as? FiveRegisterInstruction)?.registerD == publishReg,
            "shared pager and selection list register")

        val screen = mutableClassDefBy(classDefBy { it.type == SCREEN })
        val body = screen.methods.singleOrNull {
            it.name == "e" && it.returnType == "V" && AccessFlags.STATIC.isSet(it.accessFlags) &&
                    it.parameterTypes.size == 44 && it.parameterTypes[4].toString() == CHILD_PAGES &&
                    it.parameterTypes.take(4).none { type -> type.toString() in setOf("J", "D") } &&
                    it.parameterTypes[40].toString() == COMPOSER
        } ?: throw PatchException("Strict lists only: shared Home renderer not found")
        val bodyCode = body.instructions.toList()
        val start = bodyCode.one("Home startRestartGroup") { i ->
            bodyCode[i].opcode == Opcode.INVOKE_VIRTUAL &&
                    bodyCode[i].isInvoke("$COMPOSER_IMPL->o0(I)$COMPOSER") &&
                    bodyCode.getOrNull(i + 1)?.opcode == Opcode.AND_INT_LIT8
        }
        val end = bodyCode.one("Home endRestartGroup") { i ->
            bodyCode[i].opcode == Opcode.INVOKE_VIRTUAL &&
                    bodyCode[i].isInvoke("$COMPOSER_IMPL->y()Landroidx/compose/runtime/m2;")
        }
        val startCall = bodyCode[start] as FiveRegisterInstruction
        val openComposer = startCall.registerC
        val scratch = startCall.registerD
        val closeComposer = (bodyCode[end] as FiveRegisterInstruction).registerC
        // Guard the existing register layout before introducing the bypass of Home's body.
        // v12 is overwritten by the next instruction on the regular branch; v13 is
        // used only for the empty branch and is not live in the existing epilogue.
        verify(start < end && openComposer == 10 && scratch == 12 && closeComposer == 9 &&
                (bodyCode[start + 1] as? OneRegisterInstruction)?.registerA == scratch,
            "renderer registers and composition boundaries")
        val textTarget = classDefBy { it.type == "Lcom/x/home/foryou/j;" }.methods.singleOrNull {
            it.name == "d" && it.parameterTypes.map(CharSequence::toString) ==
                    listOf("Ljava/lang/String;", COMPOSER, "I") && it.returnType == "V" &&
                    AccessFlags.PUBLIC.isSet(it.accessFlags) && AccessFlags.STATIC.isSet(it.accessFlags)
        }
        verify(textTarget != null, "existing text-only composable")

        val addButton = screen.methods.singleOrNull {
            it.name == "a" && it.returnType == "V" && AccessFlags.STATIC.isSet(it.accessFlags) &&
                    it.parameterTypes.map(CharSequence::toString) ==
                    listOf("Lkotlin/jvm/functions/Function0;", COMPOSER, "I") &&
                    it.instructions.any { i -> (i as? NarrowLiteralInstruction)?.wideLiteral == 0x7f130078L }
        } ?: throw PatchException("Strict lists only: Home Add tab renderer not found")

        val select = mutableClassDefBy(classDefBy { it.type == NAV_LAMBDA })
            .methods.singleOrNull {
                it.name == "invoke" && it.parameterTypes.map(CharSequence::toString) == listOf(OBJ) &&
                        it.returnType == OBJ
            } ?: throw PatchException("Strict lists only: navigation state selection not found")
        val selectCode = select.instructions.toList()
        val selectBranch = selectCode.one("Home pages index branch") { i ->
            selectCode[i].opcode == Opcode.INVOKE_INTERFACE && selectCode[i].isInvoke("$LIST->size()I") &&
                    selectCode.getOrNull(i - 2).hasField("$PAGE_STATE->a:$LIST") &&
                    selectCode.getOrNull(i - 1).hasField("$PAGE_STATE->b:I") &&
                    selectCode.getOrNull(i + 2).isInvoke("$LIST->size()I")
        }
        val oldTabsReg = (selectCode[selectBranch - 2] as TwoRegisterInstruction).registerA
        val previousIndexReg = (selectCode[selectBranch - 1] as TwoRegisterInstruction).registerA
        val newTabsReg = (selectCode[selectBranch + 2] as FiveRegisterInstruction).registerC
        verify(oldTabsReg == 0 && previousIndexReg == 7 && newTabsReg == 6,
            "page selection register layout")

        // All binary preflight checks passed before any of these mutations.
        updates.addInstructions(
            replaceCtor - 1,
            """
            invoke-static/range { v$publishReg .. v$publishReg }, $BINDING->preferListTabs($LIST)$LIST
            move-result-object v$publishReg
            """,
        )
        updates.addInstructions(
            rawCast + 1,
            """
            invoke-static/range { v$rawReg .. v$rawReg }, $BINDING->keepRawPins($LIST)$LIST
            move-result-object v$rawReg
            """,
        )

        // The parent observes ChildPages before calling this method. Keep its restart group
        // and render the notice in its own replace group, not by returning mid-composition.
        body.addInstructionsWithLabels(start + 1, """
            invoke-static/range { p4 .. p4 }, $BINDING->shouldRenderHome($OBJ)Z
            move-result v12
            if-nez v12, :original_home
            const v12, 0x584c534f
            invoke-virtual {v10, v12}, $COMPOSER_IMPL->m0(I)V
            const-string/jumbo v12, "固定リストを読み込み中か、まだありません。リストを固定するとここに表示されます。"
            const/4 v13, 0x0
            invoke-static {v12, v10, v13}, $TEXT_NOTICE
            invoke-virtual {v10, v13}, $COMPOSER_IMPL->u(Z)V
            move-object v9, v10
            goto/32 :end_home
        """.trimIndent(),
            ExternalLabel("original_home", body.getInstruction(start + 1)),
            ExternalLabel("end_home", body.getInstruction(end)),
        )

        addButton.addInstructions(0, "return-void")

        // This merged synthetic lambda serves more than one screen. The helper returns -1
        // unless every new page is a real pinned Home List (verified exact types and ids).
        select.addInstructionsWithLabels(selectBranch, """
            invoke-static {v0, v7, v6}, $BINDING->selectionIndex($INDEX_SELECTION)I
            move-result v1
            if-ltz v1, :native_selection
            new-instance v7, $PAGE_STATE
            invoke-direct {v7, v6, v1}, $PAGE_STATE-><init>($PAGES_CONSTRUCTOR)V
            return-object v7
        """.trimIndent(),
            ExternalLabel("native_selection", select.getInstruction(selectBranch)),
        )
    }
}
