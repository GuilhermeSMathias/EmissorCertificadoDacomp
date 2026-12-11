package br.edu.utfpr.casis.backend.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DecodificadorCsvTest {

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    @Test
    void deveManterAcentosQuandoArquivoEmUtf8() {
        String texto = "Nome;RA;E-mail\nJoão Feijó;12345;joao@alunos.utfpr.edu.br\n";

        assertEquals(texto, DecodificadorCsv.decodificar(texto.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void deveRemoverBomQuandoArquivoEmUtf8ComBom() {
        String texto = "Nome;RA;E-mail\nJoão Feijó;12345;joao@alunos.utfpr.edu.br\n";
        byte[] semBom = texto.getBytes(StandardCharsets.UTF_8);
        byte[] comBom = new byte[semBom.length + 3];
        comBom[0] = (byte) 0xEF;
        comBom[1] = (byte) 0xBB;
        comBom[2] = (byte) 0xBF;
        System.arraycopy(semBom, 0, comBom, 3, semBom.length);

        String decodificado = DecodificadorCsv.decodificar(comBom);

        assertEquals(texto, decodificado);
        assertEquals('N', decodificado.charAt(0));
    }

    @Test
    void deveLerComoWindows1252QuandoArquivoNaoEhUtf8Valido() {
        String texto = "Nome;RA;E-mail\nAna Feijó;12345;ana@alunos.utfpr.edu.br\nJoão Silva;67890;joao@alunos.utfpr.edu.br\n";

        String decodificado = DecodificadorCsv.decodificar(texto.getBytes(WINDOWS_1252));

        assertEquals(texto, decodificado);
    }

    @Test
    void deveLerArquivoInteiroComoWindows1252QuandoUtf8ValidoTemUmByteWindows1252NoMeio() {
        // Decisão aceita: um único byte inválido faz o arquivo inteiro cair no Windows-1252,
        // então os acentos que estavam em UTF-8 viram dois caracteres ("ã" -> "Ã£").
        byte[] utf8 = "João;".getBytes(StandardCharsets.UTF_8);
        byte[] windows1252 = "Feijó".getBytes(WINDOWS_1252);
        byte[] misto = new byte[utf8.length + windows1252.length];
        System.arraycopy(utf8, 0, misto, 0, utf8.length);
        System.arraycopy(windows1252, 0, misto, utf8.length, windows1252.length);

        String decodificado = DecodificadorCsv.decodificar(misto);

        assertEquals("Jo\u00C3\u00A3o;Feijó", decodificado);
    }

    @Test
    void deveTrocarPorCaractereDeSubstituicaoQuandoByteIndefinidoNoWindows1252() {
        byte[] conteudo = {'A', 'n', 'a', (byte) 0x81};

        String decodificado = assertDoesNotThrow(() -> DecodificadorCsv.decodificar(conteudo));

        assertEquals("Ana\uFFFD", decodificado);
    }

    @Test
    void deveManterTextoQuandoArquivoSoTemAscii() {
        String texto = "Nome,RA,E-mail\nAna Silva,12345,ana@alunos.utfpr.edu.br\n";

        assertEquals(texto, DecodificadorCsv.decodificar(texto.getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void deveDevolverTextoVazioQuandoArquivoVazio() {
        assertEquals("", DecodificadorCsv.decodificar(new byte[0]));
        assertEquals("", DecodificadorCsv.decodificar(null));
    }
}
