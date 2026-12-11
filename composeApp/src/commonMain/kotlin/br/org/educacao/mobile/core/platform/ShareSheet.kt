package br.org.educacao.mobile.core.platform

/** Abre o share sheet nativo do sistema com um texto. */
expect fun shareText(text: String)

/** Abre o share sheet nativo com um PDF (bytes em memória). */
expect fun sharePdf(bytes: ByteArray, fileName: String)
