package app.xfeedcleanup.patches.x1252

import app.morphe.patcher.Fingerprint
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
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val BRIDGE = "Lapp/xfeedcleanup/extension/x1252/NativeSelectedMedia1252;"
private const val CONTEXT_LOCAL = "Landroidx/compose/ui/platform/AndroidCompositionLocals_androidKt;->b:Landroidx/compose/runtime/b0;"
private const val CONSUME_LOCAL = "Landroidx/compose/runtime/r0;->m(Landroidx/compose/runtime/k2;)Ljava/lang/Object;"
private const val FUNCTION0 = "Lkotlin/jvm/functions/Function0;"
private const val FUNCTION1 = "Lkotlin/jvm/functions/Function1;"
private const val IMMUTABLE = "Lkotlinx/collections/immutable/d;"
private const val COMPOSER = "Landroidx/compose/runtime/Composer;"
private const val MODIFIER = "Landroidx/compose/ui/Modifier;"
private const val STRING = "Ljava/lang/String;"
private const val OBJECT = "Ljava/lang/Object;"
private const val GALLERY_RENDERER = "Lcom/x/media/u3;"
private const val GALLERY_STATE = "Lcom/x/media/s3;"
private const val GALLERY_MENU = "Lcom/x/media/a;"
private const val POST_MENU = "Lcom/x/urt/items/post/media/u;"
private const val SAVE_ROW = "Lcom/x/ui/immersive/chrome/o1;"
private const val POST_ROW = "Lcom/x/ui/common/sheets/a;"
private const val ICON = "Lcom/x/icons/b;"
private const val POST_NATIVE = "Lcom/x/ui/common/sheets/f;->b($IMMUTABLE$FUNCTION1$MODIFIER$STRING$STRING${COMPOSER}II)V"
private const val GALLERY_NATIVE = "$GALLERY_MENU->e($FUNCTION0$FUNCTION0${FUNCTION0}Lcom/x/media/x0;$IMMUTABLE${COMPOSER}I)V"
private const val GALLERY_DISPLAY = "Lcom/x/ui/immersive/chrome/u1;->a(${FUNCTION0}Ljava/util/List;$FUNCTION0$MODIFIER${COMPOSER}II)V"
private const val GALLERY_SAVE_CTOR = "$SAVE_ROW-><init>($ICON$STRING$FUNCTION0)V"
private const val ROW_ADD = "Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z"
private const val MENU_FREEZE = "Lkotlinx/collections/immutable/a;->S(Ljava/lang/Iterable;)$IMMUTABLE"

private object PostLongPressSheet1252 : Fingerprint(
    definingClass = POST_MENU,
    name = "c",
    returnType = "V",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
    parameters = listOf(
        "Lkotlinx/collections/immutable/implementations/immutableList/a;", "F", "F",
        FUNCTION1, FUNCTION1, MODIFIER, COMPOSER, "I",
    ),
)

private object GalleryRenderer1252 : Fingerprint(
    definingClass = GALLERY_RENDERER,
    name = "invoke",
    returnType = OBJECT,
    parameters = listOf(OBJECT, OBJECT),
)

private object GalleryNativeMenu1252 : Fingerprint(
    definingClass = GALLERY_MENU,
    name = "e",
    returnType = "V",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
    parameters = listOf(FUNCTION0, FUNCTION0, FUNCTION0, "Lcom/x/media/x0;", IMMUTABLE, COMPOSER, "I"),
)

private fun Instruction.methodDescriptor(): String? =
    getReference<MethodReference>()?.let { ref ->
        "${ref.definingClass}->${ref.name}(${ref.parameterTypes.joinToString("")})${ref.returnType}"
    }

private fun Instruction.fieldDescriptor(): String? =
    getReference<FieldReference>()?.let { ref -> "${ref.definingClass}->${ref.name}:${ref.type}" }

private fun requireMediaLayout(condition: Boolean, detail: String) {
    if (!condition) throw PatchException("X 12.52 media binding mismatch: $detail")
}

private fun List<Instruction>.uniqueRange(expected: String, start: Int, count: Int): Int {
    val index = indices.filter { i ->
        this[i].opcode == Opcode.INVOKE_STATIC_RANGE && this[i].methodDescriptor() == expected
    }.singleOrNull() ?: throw PatchException("X 12.52 media binding is not unique: $expected")
    val call = this[index] as RegisterRangeInstruction
    requireMediaLayout(call.startRegister == start && call.registerCount == count, expected)
    return index
}

private fun Instruction.movesObject(target: Int, source: Int): Boolean {
    val move = this as? TwoRegisterInstruction ?: return false
    return opcode in listOf(Opcode.MOVE_OBJECT, Opcode.MOVE_OBJECT_FROM16) &&
        move.registerA == target && move.registerB == source
}

/** Copies only the clicked, already displayed post media from native media UI. */
@Suppress("unused")
val copySelectedMediaUrl1252Patch = bytecodePatch(
    name = "Copy media URL",
    description = "Copies the URL of one selected photo, video or GIF from X's native media menu.",
) {
    compatibleWith(X1252_COMPATIBILITY)
    dependsOn(x1252UiExtensionPatch)

    execute {
        val post = PostLongPressSheet1252.method
        val galleryCaller = GalleryRenderer1252.method
        val gallery = GalleryNativeMenu1252.method

        // Verify all anchors before making any edit. The three bounded scratch
        // registers below are dead at these specific, audited control-flow sites.
        requireMediaLayout(post.implementation?.registerCount == 34 &&
            galleryCaller.implementation?.registerCount == 71 &&
            gallery.implementation?.registerCount == 23, "unexpected register allocation")

        val postCode = post.instructions
        val postAt = postCode.uniqueRange(POST_NATIVE, 7, 8)
        requireMediaLayout(
            postAt >= 2 && postCode[postAt - 2].movesObject(7, 8) &&
                postCode[postAt - 1].movesObject(8, 0) &&
                postCode.getOrNull(postAt + 1)?.opcode == Opcode.CONST_4 &&
                (postCode[postAt + 1] as? OneRegisterInstruction)?.registerA == 0 &&
                (0 until postAt).count { postCode[it].methodDescriptor() == MENU_FREEZE } == 1,
            "post sheet row/callback or scratch register changed",
        )

        val callerCode = galleryCaller.instructions
        val callerAt = callerCode.uniqueRange(GALLERY_NATIVE, 7, 7)
        requireMediaLayout(
            callerCode.first().movesObject(0, 68) &&
                callerCode.take(callerAt).count {
                    it.methodDescriptor() ==
                        "Lcom/x/media/a4;-><init>(${FUNCTION1}Lcom/x/models/b5;B)V"
                } == 1 &&
                callerAt >= 2 && callerCode[callerAt - 2].movesObject(12, 46) &&
                callerCode[callerAt - 1].movesObject(11, 63) &&
                callerCode.getOrNull(callerAt + 1)?.movesObject(13, 12) == true,
            "gallery Save callback capture changed",
        )

        val galleryCode = gallery.instructions
        val displayAt = galleryCode.uniqueRange(GALLERY_DISPLAY, 6, 7)
        val saveAt = (3 until displayAt).filter { i ->
            val call = galleryCode[i] as? FiveRegisterInstruction ?: return@filter false
            galleryCode[i].opcode == Opcode.INVOKE_DIRECT &&
                galleryCode[i].methodDescriptor() == GALLERY_SAVE_CTOR &&
                galleryCode[i - 3].fieldDescriptor() == "Lcom/x/media/b1;->Save:Lcom/x/media/b1;" &&
                call.registerCount == 4 && call.registerC == 12 && call.registerD == 13 &&
                call.registerE == 1 && call.registerF == 3
        }.singleOrNull() ?: throw PatchException("X 12.52 gallery native Save row lacks a unique anchor")
        requireMediaLayout(
            galleryCode.getOrNull(saveAt + 1)?.opcode == Opcode.GOTO_16 &&
                (saveAt + 1 until displayAt).count { i ->
                    val call = galleryCode[i] as? FiveRegisterInstruction
                    call?.registerC == 9 && call.registerD == 12 &&
                        galleryCode[i].methodDescriptor() == ROW_ADD
                } == 1,
            "gallery row addition changed",
        )

        val local = classDefByOrNull("Landroidx/compose/ui/platform/AndroidCompositionLocals_androidKt;")
        requireMediaLayout(local?.fields?.count { field ->
            field.name == "b" && field.type == "Landroidx/compose/runtime/b0;"
        } == 1, "media Compose context unavailable")

        post.addInstructionsWithLabels(
            postAt,
            """
            sget-object v0, $CONTEXT_LOCAL
            invoke-virtual { v12, v0 }, $CONSUME_LOCAL
            move-result-object v0
            check-cast v0, Landroid/content/Context;
            invoke-static { v0, v7, v8 }, $BRIDGE->preparePost(Landroid/content/Context;Ljava/lang/Object;Ljava/lang/Object;)[Ljava/lang/Object;
            move-result-object v0
            if-eqz v0, :originalMediaSheet
            const/4 v7, 0x0
            aget-object v7, v0, v7
            check-cast v7, $IMMUTABLE
            const/4 v8, 0x1
            aget-object v8, v0, v8
            check-cast v8, $FUNCTION1
            """,
            ExternalLabel("originalMediaSheet", post.getInstruction(postAt)),
        )

        galleryCaller.addInstructions(
            callerAt,
            """
            move-object/from16 v1, p0
            iget-object v1, v1, $GALLERY_RENDERER->d:$GALLERY_STATE
            invoke-static { v1, v9 }, $BRIDGE->bindGallerySave(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object v9
            check-cast v9, $FUNCTION0
            """,
        )

        gallery.addInstructions(
            saveAt + 1,
            """
            sget-object v13, $CONTEXT_LOCAL
            invoke-virtual { v10, v13 }, $CONSUME_LOCAL
            move-result-object v13
            check-cast v13, Landroid/content/Context;
            invoke-static { v13, v9, v12 }, $BRIDGE->appendGallery(Landroid/content/Context;Ljava/util/List;Ljava/lang/Object;)V
            """,
        )
    }
}
