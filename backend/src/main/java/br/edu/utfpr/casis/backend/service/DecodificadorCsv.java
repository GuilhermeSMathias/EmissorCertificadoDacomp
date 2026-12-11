package br.edu.utfpr.casis.backend.service;

import lombok.extern.slf4j.Slf4j;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Regra pura para transformar os bytes de um CSV em texto, sem depender de Spring.
 * <p>
 * O CSV pode chegar em UTF-8 (Google Forms, LibreOffice, "CSV UTF-8" do Excel) ou em
 * Windows-1252 ("CSV separado por vírgulas" do Excel no Windows). A regra é:
 * <ol>
 *     <li>remove o BOM UTF-8 ({@code EF BB BF}) do início, se houver;</li>
 *     <li>tenta decodificar como UTF-8 de forma estrita (qualquer byte inválido é erro);</li>
 *     <li>se não for UTF-8 válido, decodifica como Windows-1252 e registra um aviso no log.</li>
 * </ol>
 * Todo texto ASCII é UTF-8 válido, então só arquivos com bytes acentuados fora do UTF-8
 * caem no Windows-1252.
 */
@Slf4j
final class DecodificadorCsv {

    /** Codificação usada quando o arquivo não é UTF-8 válido. */
    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    private static final byte[] BOM_UTF8 = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    private DecodificadorCsv() {
    }

    /**
     * Converte o conteúdo do CSV em texto, escolhendo entre UTF-8 e Windows-1252.
     *
     * @param conteudo bytes do arquivo, como vieram do upload.
     * @return o texto do arquivo, sem o BOM UTF-8 inicial; vazio se {@code conteudo} for nulo ou vazio.
     */
    static String decodificar(byte[] conteudo) {
        if (conteudo == null || conteudo.length == 0) {
            return "";
        }

        byte[] semBom = removerBom(conteudo);
        CharsetDecoder decodificadorUtf8 = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);

        ByteBuffer entrada = ByteBuffer.wrap(semBom);
        try {
            return decodificadorUtf8.decode(entrada).toString();
        } catch (CharacterCodingException e) {
            // Em caso de erro, o decodificador deixa a posição da entrada no início do byte inválido.
            log.warn("O arquivo CSV não estava em UTF-8 (primeiro byte inválido perto da posição {}) e foi lido como Windows-1252.",
                    entrada.position());
            return new String(semBom, WINDOWS_1252);
        }
    }

    private static byte[] removerBom(byte[] conteudo) {
        boolean temBom = conteudo.length >= BOM_UTF8.length
                && conteudo[0] == BOM_UTF8[0]
                && conteudo[1] == BOM_UTF8[1]
                && conteudo[2] == BOM_UTF8[2];
        return temBom ? Arrays.copyOfRange(conteudo, BOM_UTF8.length, conteudo.length) : conteudo;
    }
}
