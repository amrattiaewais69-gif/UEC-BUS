package edu.uec.utms.platform;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.security.CurrentUser;
import edu.uec.utms.security.Permissions;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Runtime settings (API.md §12): read for any authenticated user, write for admins. */
@RestController
@RequestMapping("/api/settings")
public class SettingController {

    private final SettingService settingService;

    public SettingController(SettingService settingService) {
        this.settingService = settingService;
    }

    @GetMapping
    public ResponseEntity<Envelope<List<SettingService.SettingDto>>> list() {
        return ResponseEntity.ok(Envelope.ok(settingService.getAll()));
    }

    @PutMapping
    @PreAuthorize("hasAuthority('" + Permissions.SETTINGS_MANAGE + "')")
    public ResponseEntity<Envelope<List<String>>> update(
            @RequestBody List<SettingService.SettingPatch> patches) {
        CurrentUser actor = CurrentUser.require();
        return ResponseEntity.ok(Envelope.ok(settingService.updateExisting(patches, actor)));
    }
}
