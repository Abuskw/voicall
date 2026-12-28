package com.voicall.voicecall.data

import android.content.Context
import android.provider.ContactsContract
import android.content.ContentValues
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
data class LocalContact(
    val displayName: String,
    val phone: String,
)

object ContactsHelper {
    /**
     * Writes a contact to the phone book (like WhatsApp does when you tap "New contact").
     *
     * Returns:
     *  - "SAVED" if the contact was written successfully
     *  - "EXISTS" if a contact with this phone number already exists
     *  - "FAILED" if the write failed for some other reason
     */
    fun writeContact(context: Context, name: String, phone: String): String {
        val normalized = normalizePhone(phone) ?: return "FAILED"

        // Check if already exists (any contact with this phone)
        if (contactExists(context, normalized)) {
            return "EXISTS"
        }

        // Find an account to attach the RawContact to
        // Prefer the first Google account; fall back to local phone account
        val account = pickAccount(context)

        val rawContactValues = ContentValues().apply {
            put(RawContacts.ACCOUNT_TYPE, account?.type)
            put(RawContacts.ACCOUNT_NAME, account?.name)
        }
        val rawUri = context.contentResolver.insert(RawContacts.CONTENT_URI, rawContactValues)
            ?: return "FAILED"
        val rawContactId = rawUri.lastPathSegment?.toLongOrNull() ?: return "FAILED"

        try {
            // Add the name
            val nameValues = ContentValues().apply {
                put(Data.RAW_CONTACT_ID, rawContactId)
                put(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                put(StructuredName.DISPLAY_NAME, name)
            }
            context.contentResolver.insert(Data.CONTENT_URI, nameValues)

            // Add the phone number
            val phoneValues = ContentValues().apply {
                put(Data.RAW_CONTACT_ID, rawContactId)
                put(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
                put(Phone.NUMBER, phone)
                put(Phone.TYPE, Phone.TYPE_MOBILE)
            }
            context.contentResolver.insert(Data.CONTENT_URI, phoneValues)

            return "SAVED"
        } catch (e: Exception) {
            android.util.Log.e("CONTACTS", "writeContact failed", e)
            // Roll back the raw contact to avoid an empty half-created entry
            try {
                context.contentResolver.delete(rawUri, null, null)
            } catch (_: Exception) { }
            return "FAILED"
        }
    }

    private fun contactExists(context: Context, phone: String): Boolean {
        val uri = android.net.Uri.withAppendedPath(
            Phone.CONTENT_FILTER_URI,
            android.net.Uri.encode(phone),
        )
        val cursor = context.contentResolver.query(
            uri,
            arrayOf(Phone._ID),
            null, null, null,
        )
        cursor?.use {
            return it.moveToFirst()
        }
        return false
    }

    private data class AccountInfo(val type: String?, val name: String?)

    private fun pickAccount(context: Context): AccountInfo? {
        // Try Google first
        val googleUri = RawContacts.CONTENT_URI.buildUpon()
            .appendQueryParameter(RawContacts.ACCOUNT_NAME, null)
            .build()
        // Simpler: query accounts with same type as contacts
        val accounts = android.accounts.AccountManager.get(context).getAccountsByType("com.google")
        if (accounts.isNotEmpty()) {
            return AccountInfo("com.google", accounts[0].name)
        }

        // Fall back to local phone account (device-only contact)
        return AccountInfo(null, null)
    }
    fun readContacts(context: Context): List<LocalContact> {
        val result = mutableListOf<LocalContact>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
        )
        cursor?.use {
            val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (it.moveToNext()) {
                val name = it.getString(nameIdx) ?: continue
                val rawNumber = it.getString(numIdx) ?: continue
                val normalized = normalizePhone(rawNumber) ?: continue
                result.add(LocalContact(name.trim(), normalized))
            }
        }
        return result.distinctBy { it.phone }
    }

    /**
     * Normalizes Nigerian phone numbers to 234XXXXXXXXXX format.
     * Handles: 0801..., +234801..., 234801..., 801... (10 digits)
     * Returns null if the number doesn't match Nigerian format.
     */
    fun normalizePhone(raw: String): String? {
        val digits = raw.replace(Regex("\\D"), "")
        // +234 0XXXXXXXXX → 234XXXXXXXXXX
        if (digits.startsWith("2340") && digits.length == 14) {
            return "234" + digits.drop(4)
        }
        return when {
            digits.startsWith("234") && digits.length >= 13 -> digits.take(13)
            digits.startsWith("0") && digits.length >= 11 -> "234" + digits.drop(1).take(10)
            digits.length == 10 &&
                    (digits.startsWith("7") || digits.startsWith("8") || digits.startsWith("9")) ->
                "234" + digits
            else -> null
        }
    }
}