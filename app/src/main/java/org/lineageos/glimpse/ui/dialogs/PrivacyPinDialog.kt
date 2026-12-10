/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui.dialogs

import android.content.Context
import android.content.DialogInterface
import android.view.LayoutInflater
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.lineageos.glimpse.R
import org.lineageos.glimpse.utils.privacy.PrivacyLockManager

/**
 * Privacy PIN dialog that prompts the user to set up or verify
 * their 4-6 digit privacy PIN to access the Locked Album or ID & License Safe.
 *
 * A standard M3 alert dialog (round 11): lock icon, headline, supporting text,
 * one outlined text field whose error line reports wrong input, and text buttons.
 */
class PrivacyPinDialog(
    private val context: Context,
    private val onCancel: (() -> Unit)? = null,
    private val onSuccess: () -> Unit,
) {
    private var dialog: AlertDialog? = null
    private var isSettingUp = !PrivacyLockManager.isPinSet(context)
    private var pendingFirstPin: String? = null
    private var authenticated = false

    fun show(forcePrompt: Boolean = false) {
        if (!forcePrompt && PrivacyLockManager.isSessionUnlocked()) {
            onSuccess()
            return
        }

        val view = LayoutInflater.from(context).inflate(R.layout.dialog_privacy_pin, null)
        val inputLayout = view.findViewById<TextInputLayout>(R.id.pinInputLayout)
        val editText = view.findViewById<TextInputEditText>(R.id.pinEditText)

        fun titleRes() = when {
            !isSettingUp -> R.string.privacy_pin_enter_title
            pendingFirstPin == null -> R.string.privacy_pin_create_title
            else -> R.string.privacy_pin_confirm_title
        }

        fun messageRes() = when {
            !isSettingUp -> R.string.privacy_pin_enter_subtitle
            pendingFirstPin == null -> R.string.privacy_pin_create_subtitle
            else -> R.string.privacy_pin_confirm_subtitle
        }

        fun confirmRes() = when {
            !isSettingUp -> R.string.privacy_pin_unlock
            pendingFirstPin == null -> R.string.privacy_pin_next
            else -> R.string.privacy_pin_done
        }

        fun updateUiState() {
            inputLayout.error = null
            editText.text?.clear()
            dialog?.setTitle(titleRes())
            dialog?.setMessage(context.getString(messageRes()))
            dialog?.getButton(DialogInterface.BUTTON_POSITIVE)?.setText(confirmRes())
        }

        fun showError(messageRes: Int) {
            inputLayout.error = context.getString(messageRes)
            editText.text?.clear()
        }

        fun handleConfirm() {
            val pin = editText.text?.toString()?.trim() ?: ""
            if (pin.length < 4) {
                showError(R.string.privacy_pin_too_short)
                return
            }

            if (isSettingUp) {
                if (pendingFirstPin == null) {
                    pendingFirstPin = pin
                    updateUiState()
                } else if (pin == pendingFirstPin) {
                    PrivacyLockManager.setPin(context, pin)
                    authenticated = true
                    dialog?.dismiss()
                    onSuccess()
                } else {
                    pendingFirstPin = null
                    updateUiState()
                    showError(R.string.privacy_pin_mismatch)
                }
            } else if (PrivacyLockManager.verifyPin(context, pin)) {
                authenticated = true
                dialog?.dismiss()
                onSuccess()
            } else {
                showError(R.string.privacy_pin_incorrect)
            }
        }

        editText.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                handleConfirm()
                true
            } else {
                false
            }
        }

        dialog = MaterialAlertDialogBuilder(context)
            .setIcon(R.drawable.ic_lock)
            .setTitle(titleRes())
            .setMessage(messageRes())
            .setView(view)
            .setNegativeButton(android.R.string.cancel, null)
            // Replaced in onShow so a wrong PIN keeps the dialog open.
            .setPositiveButton(confirmRes(), null)
            .setCancelable(true)
            .setOnDismissListener {
                if (!authenticated) {
                    onCancel?.invoke()
                }
            }
            .create()

        dialog?.setOnShowListener {
            dialog?.getButton(DialogInterface.BUTTON_POSITIVE)?.setOnClickListener { handleConfirm() }
            editText.postDelayed({
                editText.requestFocus()
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT)
            }, 100)
        }

        dialog?.show()
    }
}
