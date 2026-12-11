package br.org.educacao.mobile.core.session

/**
 * Porta mínima de sessão para chamadas autenticadas.
 *
 * O M02 (OIDC PKCE + armazenamento seguro) ainda não existe; até lá a única
 * implementação disponível é [NoAccessTokenProvider], que devolve null e faz
 * os repositórios autenticados responderem [br.org.educacao.mobile.core.network.ApiError.Unauthorized]
 * sem tocar na rede. O M02 deve fornecer a implementação OIDC aqui, sem
 * alterar os repositórios.
 */
fun interface AccessTokenProvider {
    suspend fun accessToken(): String?
}

object NoAccessTokenProvider : AccessTokenProvider {
    override suspend fun accessToken(): String? = null
}
