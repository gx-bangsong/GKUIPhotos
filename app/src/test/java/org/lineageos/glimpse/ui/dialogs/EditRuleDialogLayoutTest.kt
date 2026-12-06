/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui.dialogs

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Ticket 04: in the smart-album rule dialog the field label (TextInputLayout hint)
 * and an EditText hint were both drawn in the same spot, so the two keyword
 * fields showed overlapping text. Each field must have exactly one label; the
 * examples belong in placeholder/helper text, which M3 draws elsewhere.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditRuleDialogLayoutTest {
    private fun inflate(): View {
        val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Glimpse)
        return LayoutInflater.from(context).inflate(R.layout.dialog_edit_rule, null)
    }

    private fun layouts(root: View): List<TextInputLayout> = when (root) {
        is TextInputLayout -> listOf(root)
        is ViewGroup -> (0 until root.childCount).flatMap { layouts(root.getChildAt(it)) }
        else -> emptyList()
    }

    @Test fun everyFieldHasOneLabelAndNoInnerHint() {
        val fields = layouts(inflate())
        assertEquals(4, fields.size)
        fields.forEach { field ->
            val edit = field.editText as TextInputEditText
            val name = field.resources.getResourceEntryName(edit.id)
            assertFalse("$name has no label", field.hint.isNullOrEmpty())
            val ownHint = ownHint(edit)
            assertTrue("$name draws its own hint over the label: $ownHint", ownHint.isNullOrEmpty())
        }
    }

    @Test fun keywordExamplesMoveToPlaceholderAndHelper() {
        val root = inflate()
        val path = root.findViewById<TextInputEditText>(R.id.inputPath).parentLayout()
        val sw = root.findViewById<TextInputEditText>(R.id.inputSw).parentLayout()
        val res = root.resources
        assertEquals(res.getString(R.string.smart_album_rule_path_hint), path.placeholderText?.toString())
        assertEquals(res.getString(R.string.smart_album_rule_sw_hint), sw.placeholderText?.toString())
        assertEquals(res.getString(R.string.smart_album_rule_keywords_helper), sw.helperText?.toString())
    }

    /**
     * TextInputEditText.getHint() reports the layout's label while the layout
     * provides one, which would hide the bug; read the TextView's own hint.
     */
    private fun ownHint(edit: TextView): CharSequence? =
        TextView::class.java.getDeclaredField("mHint").apply { isAccessible = true }.get(edit) as CharSequence?

    private fun View.parentLayout(): TextInputLayout {
        var v = parent
        while (v != null && v !is TextInputLayout) v = v.parent
        return v as TextInputLayout
    }
}
