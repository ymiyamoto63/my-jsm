package com.example.backend.servicedesk.requestmove.web;

import com.example.backend.platform.identity.application.SignedInUser;
import com.example.backend.platform.itservice.domain.ItServiceKey;
import com.example.backend.platform.itservice.domain.RequestTypeId;
import com.example.backend.servicedesk.request.domain.RequestKey;
import com.example.backend.servicedesk.requestmove.application.RequestMoves;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class RequestMoveController {

    record MoveBody(@NotNull String itServiceKey, @NotNull UUID requestTypeId) {}

    record RequestTypeOption(UUID id, String name) {}

    record DestinationResponse(String key, String name, List<RequestTypeOption> requestTypes) {

        static DestinationResponse of(RequestMoves.Destination destination) {
            return new DestinationResponse(
                    destination.itService().key().value(),
                    destination.itService().details().name(),
                    destination.requestTypes().stream()
                            .map(type -> new RequestTypeOption(type.id().value(), type.name()))
                            .toList());
        }
    }

    record KeyResponse(String key) {}

    private final RequestMoves moves;

    RequestMoveController(RequestMoves moves) {
        this.moves = moves;
    }

    @GetMapping("/api/requests/{key}/destinations")
    List<DestinationResponse> destinations(@PathVariable String key) {
        return moves.destinations(RequestKey.parse(key)).stream()
                .map(DestinationResponse::of)
                .toList();
    }

    @PostMapping("/api/requests/{key}/move")
    KeyResponse move(
            @AuthenticationPrincipal SignedInUser signedIn,
            @PathVariable String key,
            @Valid @RequestBody MoveBody body) {
        return new KeyResponse(moves.move(
                        signedIn.user(),
                        RequestKey.parse(key),
                        new ItServiceKey(body.itServiceKey()),
                        new RequestTypeId(body.requestTypeId()))
                .key()
                .value());
    }

    @GetMapping("/api/request-keys/{givenKey}")
    KeyResponse currentKey(@AuthenticationPrincipal SignedInUser signedIn, @PathVariable String givenKey) {
        return new KeyResponse(
                moves.currentKeyOf(signedIn.user(), RequestKey.parse(givenKey)).value());
    }
}
