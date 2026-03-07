package com.example.mathmatch.modules.files;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import com.example.mathmatch.shared.exception.FileStorageException;
import com.example.mathmatch.shared.exception.MyFileNotFoundException;

class FileStorageServiceTest {

    // O JUnit 5 cria uma pasta temporária para rodar os testes e a destrói no final
    @TempDir
    Path tempDir;

    private FileStorageService fileStorageService;

    @BeforeEach
    void setUp() {
        // Injetamos o caminho da pasta temporária no construtor do serviço
        fileStorageService = new FileStorageService(tempDir.toString());
    }

    @Test
    @DisplayName("Deve armazenar um arquivo válido (JPG, PNG, PDF) com sucesso")
    void shouldStoreValidFileSuccessfully() {
        // Cria um arquivo simulado em memória
        MockMultipartFile mockFile = new MockMultipartFile(
                "file",
                "documento_teste.pdf",
                "application/pdf",
                "Conteúdo Fake do PDF".getBytes()
        );

        String fileUrl = fileStorageService.storeFile(mockFile);

        assertNotNull(fileUrl);
        assertTrue(fileUrl.startsWith("/api/v1/files/avatar-"));
        assertTrue(fileUrl.endsWith(".pdf"));
    }

    @Test
    @DisplayName("Deve rejeitar arquivo com extensão não permitida (ex: .exe)")
    void shouldRejectInvalidFileExtension() {
        MockMultipartFile mockFile = new MockMultipartFile(
                "file",
                "virus.exe",
                "application/x-msdownload",
                "código malicioso".getBytes()
        );

        FileStorageException exception = assertThrows(
                FileStorageException.class,
                () -> fileStorageService.storeFile(mockFile)
        );

        assertEquals("Tipo de arquivo inválido ou não suportado. Use JPG, PNG ou PDF.", exception.getMessage());
    }

    @Test
    @DisplayName("Deve lançar erro ao tentar armazenar arquivo sem nome original")
    void shouldThrowExceptionWhenOriginalFilenameIsNull() {
        MultipartFile mockFile = mock(MultipartFile.class);
        when(mockFile.getOriginalFilename()).thenReturn(null);

        assertThrows(NullPointerException.class, () -> fileStorageService.storeFile(mockFile));
    }
    @Test
    @DisplayName("Deve carregar um arquivo existente como Resource")
    void shouldLoadFileAsResourceSuccessfully() throws IOException {
        String testFileName = "avatar-teste.png";
        Path filePath = tempDir.resolve(testFileName);
        Files.writeString(filePath, "dados da imagem");

        Resource resource = fileStorageService.loadFileAsResource(testFileName);

        assertNotNull(resource);
        assertTrue(resource.exists());
    }

    @Test
    @DisplayName("Deve lançar erro ao tentar carregar um arquivo que não existe")
    void shouldThrowExceptionWhenLoadingNonExistentFile() {
        assertThrows(
                MyFileNotFoundException.class,
                () -> fileStorageService.loadFileAsResource("arquivo_fantasma.jpg")
        );
    }

    @Test
    @DisplayName("Segurança: Deve bloquear Path Traversal na leitura do arquivo")
    void shouldBlockPathTraversalWhenLoadingFile() {
        // Tenta buscar um arquivo fora da pasta usando "../"
        assertThrows(
                MyFileNotFoundException.class,
                () -> fileStorageService.loadFileAsResource("../../../../etc/passwd")
        );
    }

    @Test
    @DisplayName("Deve deletar um arquivo existente com sucesso")
    void shouldDeleteFileSuccessfully() throws IOException {
        // Prepara o cenário
        String testFileName = "avatar-para-deletar.jpg";
        Path filePath = tempDir.resolve(testFileName);
        Files.writeString(filePath, "dados a serem apagados");

        assertTrue(Files.exists(filePath));

        // Executa a deleção simulando a URL do banco de dados
        fileStorageService.deleteFile("/api/v1/files/" + testFileName);

        assertFalse(Files.exists(filePath), "O arquivo deveria ter sido deletado do disco");
    }

    @Test
    @DisplayName("Deve ignorar deleção se a URL for inválida ou nula")
    void shouldIgnoreDeletionWhenUrlIsInvalid() {
        assertDoesNotThrow(() -> fileStorageService.deleteFile(null));
        assertDoesNotThrow(() -> fileStorageService.deleteFile("url_qualquer_sem_files"));
    }

    @Test
    @DisplayName("Segurança: Deve bloquear Path Traversal ao tentar deletar arquivo")
    void shouldBlockPathTraversalWhenDeletingFile() {
    	assertThrows(
                MyFileNotFoundException.class,
                () -> fileStorageService.deleteFile("/api/v1/files/..\\sistema32.dll")
        );
    }
    
    // =========================================================================
    // NOVOS TESTES PARA COBRIR CONDIÇÕES NULAS E ERROS DE DISCO (IO)
    // =========================================================================

    @Test
    @DisplayName("Deve rejeitar arquivo que não possui nenhuma extensão (extension == null)")
    void shouldRejectFileWithNoExtension() {
        MockMultipartFile mockFile = new MockMultipartFile(
                "file",
                "arquivo_sem_extensao", 
                "application/octet-stream",
                "dados".getBytes()
        );

        FileStorageException exception = assertThrows(
                FileStorageException.class,
                () -> fileStorageService.storeFile(mockFile)
        );

        assertEquals("Tipo de arquivo inválido ou não suportado. Use JPG, PNG ou PDF.", exception.getMessage());
    }

    @Test
    @DisplayName("Deve capturar IOException e lançar FileStorageException ao salvar arquivo")
    void shouldThrowExceptionOnIoErrorWhenStoring() throws IOException {
        MultipartFile mockFile = mock(MultipartFile.class);
        
        when(mockFile.getOriginalFilename()).thenReturn("foto.jpg");
        when(mockFile.getInputStream()).thenThrow(new IOException("Disco cheio"));

        FileStorageException exception = assertThrows(
                FileStorageException.class,
                () -> fileStorageService.storeFile(mockFile)
        );

        assertTrue(exception.getMessage().contains("Falha ao armazenar o arquivo"));
    }

    @Test
    @DisplayName("Segurança: validateFileNameStrictly deve rejeitar nome nulo ou vazio")
    void shouldRejectNullOrEmptyFileName() {
        assertThrows(
                MyFileNotFoundException.class,
                () -> fileStorageService.loadFileAsResource(null)
        );

        assertThrows(
                MyFileNotFoundException.class,
                () -> fileStorageService.loadFileAsResource("   ")
        );
    }
}