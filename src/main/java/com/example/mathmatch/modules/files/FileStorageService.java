package com.example.mathmatch.modules.files;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.example.mathmatch.shared.exception.FileStorageException;
import com.example.mathmatch.shared.exception.MyFileNotFoundException;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.*;
import java.util.Objects;
import java.util.UUID;

@Service
@Slf4j
public class FileStorageService {

    private final Path fileStorageLocation;

    public FileStorageService(@Value("${file.upload-dir:uploads}") String uploadDir) {
        this.fileStorageLocation = Paths.get(uploadDir).toAbsolutePath().normalize();
        
        try {
            Files.createDirectories(this.fileStorageLocation);
        } catch (IOException ex) {
            throw new FileStorageException("Não foi possível criar o diretório de uploads.", ex);
        }
    }

    public String storeFile(MultipartFile file) {
        return storeFile(file, "avatar");
    }

    public String storeFile(MultipartFile file, String prefix) {
        String originalFileName = StringUtils.cleanPath(
            Objects.requireNonNull(file.getOriginalFilename(), "O nome do arquivo não pode ser nulo")
        );
        
        try {
            String extension = StringUtils.getFilenameExtension(originalFileName);

            if (extension == null || !extension.matches("(?i)^(jpg|jpeg|png|pdf)$")) {
                throw new FileStorageException("Tipo de arquivo inválido ou não suportado. Use JPG, PNG ou PDF.");
            }

            String fileName = prefix + "-" + UUID.randomUUID() + "." + extension.toLowerCase();

            Path targetLocation = this.fileStorageLocation.resolve(fileName);
            Files.copy(file.getInputStream(), targetLocation, StandardCopyOption.REPLACE_EXISTING);

            return "/api/v1/files/" + fileName; 
            
        } catch (IOException ex) {
            throw new FileStorageException("Falha ao armazenar o arquivo.", ex);
        }
    }

    public Resource loadFileAsResource(String fileName) {
        try {
            validateFileNameStrictly(fileName);

            Path filePath = this.fileStorageLocation.resolve(fileName).normalize();

            if (!filePath.startsWith(this.fileStorageLocation)) {
                throw new MyFileNotFoundException("Tentativa de acesso não autorizado.");
            }

            Resource resource = new UrlResource(filePath.toUri());
            
            if (resource.exists() || resource.isReadable()) {
                return resource;
            } else {
                throw new MyFileNotFoundException("Arquivo não encontrado ou ilegível: " + fileName);
            }
        } catch (MalformedURLException ex) {
            throw new MyFileNotFoundException("Erro no caminho do arquivo: " + fileName);
        }
    }

    public void deleteFile(String fileUrl) {
        if (fileUrl == null || !fileUrl.contains("/files/")) return;
        
        try {
            String fileName = fileUrl.substring(fileUrl.lastIndexOf("/") + 1);
            
            validateFileNameStrictly(fileName);
            
            Path filePath = this.fileStorageLocation.resolve(fileName).normalize();
            
            if (filePath.startsWith(this.fileStorageLocation)) {
                Files.deleteIfExists(filePath);
            }
        } catch (IOException e) {
            log.warn("Não foi possível remover o arquivo físico", e);
        }
    }

    /**
     * Validador estrito que garante que o nome do arquivo recebido contém 
     * APENAS letras, números, hifens, underlines e pontos.
     * Isso destrói qualquer chance de Path Traversal (ex: uso de barras ou escapes).
     */
    private void validateFileNameStrictly(String fileName) {
        if (fileName == null || fileName.isBlank() || !fileName.matches("^[a-zA-Z0-9_\\-\\.]+$")) {
            throw new MyFileNotFoundException("Nome de arquivo suspeito ou inválido.");
        }
    }
}