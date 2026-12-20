package br.com.zeneto.api.user.service;

import java.util.UUID;

/**
 * Cancela as visitas de quem deixou de ser um promotor ativo. Definida aqui e implementada em {@code visit}, para
 * que usuários não dependam de visitas (ADR 0002).
 */
public interface PromoterVisitCanceler {

    /**
     * Exige uma transação em andamento, com o usuário bloqueado para escrita.
     *
     * @return quantidade de visitas canceladas
     */
    int cancelFutureVisitsOfPromoter(UUID promoterId);
}
