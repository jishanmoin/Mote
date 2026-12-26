package com.mote.app.core.common
object MoteLog { fun w(message: String, t: Throwable? = null) { System.err.println("MoteLog: " + message + " " + (t?.toString() ?: "")); t?.printStackTrace() } }
