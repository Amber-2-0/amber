// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data

import com.google.firebase.functions.FirebaseFunctionsException
import java.io.IOException

/**
 * A Cloud Functions error with [code], the way the SDK builds it: its constructors aren't public.
 *
 * @param details what the function put in the error, e.g. `mapOf("reason" to "NO_ROUTE")`.
 */
fun functionsException(
    code: FirebaseFunctionsException.Code,
    details: Any? = null,
    message: String = code.name,
): FirebaseFunctionsException =
    FirebaseFunctionsException::class
        .java
        .getConstructor(
            String::class.java,
            FirebaseFunctionsException.Code::class.java,
            Any::class.java,
        )
        .newInstance(message, code, details)

/**
 * A request the SDK couldn't send: it wraps the IOException as `INTERNAL`, as it does offline.
 *
 * @param cause the network error, e.g. the failed host lookup.
 */
fun offlineFunctionsException(
    cause: IOException = IOException("Offline")
): FirebaseFunctionsException =
    FirebaseFunctionsException::class
        .java
        // The constructor with a cause refuses a null one, so only this error uses it
        .getConstructor(
            String::class.java,
            FirebaseFunctionsException.Code::class.java,
            Any::class.java,
            Throwable::class.java,
        )
        .newInstance(
            FirebaseFunctionsException.Code.INTERNAL.name,
            FirebaseFunctionsException.Code.INTERNAL,
            null,
            cause,
        )
