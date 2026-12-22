package com.forensight.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import com.forensight.backend.model.Case;
import com.forensight.backend.repository.*;

class ForensicCoreTests {
    @TempDir Path temp;

    @Test void elaDoesNotRewardCompressionAnomalies() {
        assertEquals(1, ElaAnalysisService.authenticityIndicator(0));
        assertEquals(.5, ElaAnalysisService.authenticityIndicator(4));
        assertEquals(0, ElaAnalysisService.authenticityIndicator(8));
        assertEquals(0, ElaAnalysisService.authenticityIndicator(20));
        assertThrows(IllegalArgumentException.class, () -> ElaAnalysisService.authenticityIndicator(Double.NaN));
    }

    @Test void realJpegAndPngFormatsAndEla() throws IOException {
        byte[] jpeg = image("jpg");
        byte[] png = image("png");
        ImageValidation.validate(new ByteArrayInputStream(jpeg), true);
        ImageValidation.validate(new ByteArrayInputStream(png), false);
        assertThrows(IllegalArgumentException.class,
                () -> ImageValidation.validate(new ByteArrayInputStream(png), true));
        assertThrows(IllegalArgumentException.class,
                () -> ImageValidation.validate(new ByteArrayInputStream(new byte[]{1,2,3}), true));
        Path file = temp.resolve("test.jpg");
        Files.write(file, jpeg);
        var ela = new ElaAnalysisService();
        assertEquals("LIKELY_AUTHENTIC", ela.analyze(file.toString()).getResult());
        Path map = Path.of(ela.generateElaImage(file.toString(), "test"));
        try { assertNotNull(ImageIO.read(map.toFile())); } finally { Files.deleteIfExists(map); }
        Path pngFile = temp.resolve("test.png");
        Files.write(pngFile, png);
        assertEquals("UNSUPPORTED", ela.analyze(pngFile.toString()).getResult());
    }

    @Test void oversizeImageHeaderRejectedBeforeDecode() throws IOException {
        // A valid PNG signature and IHDR with an over-limit dimension; no large pixel buffer.
        var bytes = new ByteArrayOutputStream();
        var stream = new java.io.DataOutputStream(bytes);
        stream.writeLong(0x89504E470D0A1A0AL);
        stream.writeInt(13);
        var chunk = new ByteArrayOutputStream();
        var data = new java.io.DataOutputStream(chunk);
        data.writeBytes("IHDR");
        data.writeInt(10000); data.writeInt(10000);
        data.write(new byte[]{8,2,0,0,0});
        byte[] header = chunk.toByteArray();
        stream.write(header);
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(header);
        stream.writeInt((int)crc.getValue());
        assertThrows(IllegalArgumentException.class,
                () -> ImageValidation.validate(new ByteArrayInputStream(bytes.toByteArray()), false));
    }

    @Test void hashesOriginalUploadAndRejectsFalseExtension() throws IOException {
        var evidenceRepo = mock(EvidenceRepository.class);
        var cases = mock(CaseRepository.class);
        var storage = mock(EvidenceFileStorageService.class);
        when(cases.existsById("case")).thenReturn(true);
        when(storage.save(any(java.io.InputStream.class), anyString(), eq("image/jpeg"))).thenReturn("gridfs:example");
        when(evidenceRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        var service = new EvidenceService(evidenceRepo, mock(AnalysisResultRepository.class), cases, storage, 4194304);
        byte[] jpeg = image("jpg");
        var item = service.uploadEvidence("case", new MockMultipartFile("file", "../evidence.jpg", "image/jpeg", jpeg));
        assertEquals("evidence.jpg", item.getFileName());
        assertEquals(EvidenceDigest.sha256(new ByteArrayInputStream(jpeg)), item.getSha256());
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", EvidenceDigest.sha256(new ByteArrayInputStream("abc".getBytes())));
        assertThrows(IllegalArgumentException.class, () -> service.uploadEvidence("case",
                new MockMultipartFile("file", "false.jpg", "image/jpeg", image("png"))));
        verify(storage, times(1)).save(any(java.io.InputStream.class), anyString(), anyString());
    }

    @Test void legacyStorageCannotReadOrDeleteOutsideUploads() throws IOException {
        var storage = new EvidenceFileStorageService(mock(GridFsTemplate.class));
        Path outside = Files.writeString(temp.resolve("private.txt"), "synthetic");
        assertThrows(IOException.class, () -> storage.readAllBytes(outside.toString()));
        assertThrows(IOException.class, () -> storage.delete(outside.toString()));
        assertTrue(Files.exists(outside));
    }

    @Test void caseCreationDoesNotAcceptAnExistingIdOrArbitraryStatus() {
        var repo = mock(CaseRepository.class);
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        var service = new CaseService(repo, mock(EvidenceService.class));
        Case supplied = new Case("  investigation  ", "sample", "OPEN");
        supplied.setId("existing");
        Case created = service.createCase(supplied);
        assertNull(created.getId());
        assertEquals("investigation", created.getTitle());
        assertThrows(IllegalArgumentException.class, () -> service.createCase(new Case("a","", "INVALID")));
        assertThrows(IllegalArgumentException.class, () -> service.createCase(new Case(" ","", "OPEN")));
        verify(repo, times(1)).save(any());
    }

    private static byte[] image(String format) throws IOException {
        var buffer = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB), format, buffer);
        return buffer.toByteArray();
    }
}
