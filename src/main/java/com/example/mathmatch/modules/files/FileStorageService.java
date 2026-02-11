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
        String originalFileName = StringUtils.cleanPath(
            Objects.requireNonNull(file.getOriginalFilename(), "O nome do arquivo não pode ser nulo")
        );
        
        try {
            if (originalFileName.contains("..")) {
                throw new FileStorageException("Nome de arquivo inválido: " + originalFileName);
            }

            String extension = "";
            int i = originalFileName.lastIndexOf('.');
            if (i > 0) {
                extension = originalFileName.substring(i);
            }

            String fileName = "avatar-" + UUID.randomUUID() + extension;

            Path targetLocation = this.fileStorageLocation.resolve(fileName);
            Files.copy(file.getInputStream(), targetLocation, StandardCopyOption.REPLACE_EXISTING);

            return "/api/v1/files/" + fileName; 
            
        } catch (IOException ex) {
            throw new FileStorageException("Falha ao armazenar o arquivo.", ex);
        }
    }

    /**
     * Carrega o arquivo garantindo que ele esteja DENTRO do diretório permitido.
     * Resolve a vulnerabilidade "construct path from user-controlled data".
     */
    public Resource loadFileAsResource(String fileName) {
        try {
            Path filePath = this.fileStorageLocation.resolve(fileName).normalize();

            if (!filePath.startsWith(this.fileStorageLocation)) {
                throw new MyFileNotFoundException("Tentativa de acesso não autorizado fora do diretório permitido.");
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
            Path filePath = this.fileStorageLocation.resolve(fileName).normalize();
            
            if (filePath.startsWith(this.fileStorageLocation)) {
                Files.deleteIfExists(filePath);
            }
        } catch (IOException e) {
            log.warn("Não foi possível remover o arquivo físico: {}", e.getMessage());
        }
    }
}