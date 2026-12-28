package com.voicall.voicecall.data

import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import okhttp3.ResponseBody
import retrofit2.Response
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

private data class ServerError(
    val message: String? = null,
    val error: String? = null,
    val statusCode: Int? = null,
    val code: String? = null,
)

object ErrorMapper {

    /** Map a thrown exception (network failure, etc.) to a user-facing message. */
    fun fromException(e: Exception): String = when (e) {
        is UnknownHostException -> "No internet connection. Check your network."
        is SocketTimeoutException -> "Connection timed out. Your network may be slow."
        is ConnectException -> "Can't reach Voicall servers. Check your connection."
        is IOException -> "Network error. Check your connection."
        else -> "Something went wrong. Try again."
    }

    /** Map a failed Retrofit response to a user-facing message. */
    fun fromResponse(res: Response<*>): String {
        val code = res.code()
        val serverError = parseServerError(res.errorBody())
        val serverMsg = serverError?.message ?: serverError?.error

        when (serverError?.code) {
            "SELF_BUSY" -> return "You are already on a call."
            "OTHER_BUSY" -> return "This person is already on a call."
        }

        // Specific server messages → friendlier overrides
        when (serverMsg) {
            "Callee has no device" -> return "This person can't be reached right now."
            "Callee not found" -> return "This person is no longer on Voicall."
            "Call not ringing" -> return "This call has already ended."
            "OTP send failed" -> return "Couldn't send the code. Try again."
            "OTP verify failed" -> return "Couldn't verify the code. Try again."
            "OTP expired" -> return "That code has expired. Request a new one."
            "Wrong code" -> return "That code is incorrect. Check it and try again."
            "Wait before retrying" -> return "Please wait a minute before requesting another code."
            "Push failed" -> return "Couldn't send the call invitation."
        }

        // Prefer non-generic server messages
        if (!serverMsg.isNullOrBlank() && !isGenericError(serverMsg)) {
            return serverMsg
        }

        return when (code) {
            400 -> "Something's wrong with that request."
            401 -> "Your session expired. Please log in again."
            403 -> "You can't do that right now."
            404 -> "Not found."
            429 -> "Too many attempts. Wait a minute and try again."
            in 500..599 -> "Server is having problems. Try again in a moment."
            else -> "Something went wrong ($code)."
        }
    }

    private fun parseServerError(body: ResponseBody?): ServerError? {
        if (body == null) return null
        return try {
            val json = body.string()
            Gson().fromJson(json, ServerError::class.java)
        } catch (_: JsonSyntaxException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun isGenericError(msg: String): Boolean =
        msg.equals("Unauthorized", ignoreCase = true) ||
                msg.equals("Not Found", ignoreCase = true) ||
                msg.equals("Forbidden", ignoreCase = true) ||
                msg.equals("Bad Request", ignoreCase = true) ||
                msg.equals("Internal Server Error", ignoreCase = true)
}