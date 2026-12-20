package br.com.zeneto.api.shared.exception;

/** Página tão alta que o banco não consegue calcular sua posição; resposta 400. */
public class PageOutOfRangeException extends RuntimeException {

    public PageOutOfRangeException() {
        super("número de página acima do limite");
    }
}
