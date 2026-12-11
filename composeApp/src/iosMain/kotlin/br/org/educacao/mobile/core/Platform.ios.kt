package br.org.educacao.mobile.core

import platform.UIKit.UIDevice

actual fun platformName(): String = UIDevice.currentDevice.systemName() + " " + UIDevice.currentDevice.systemVersion
