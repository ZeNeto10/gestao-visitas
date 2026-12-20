package br.com.zeneto.api.user.mapper;

import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.dto.PromoterDetailsResponse;
import br.com.zeneto.api.user.dto.PromoterResponse;
import br.com.zeneto.api.user.dto.UpdatedUserResponse;
import br.com.zeneto.api.user.dto.UserResponse;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    public UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.isActive(),
                user.getCreatedAt());
    }

    public PromoterResponse toPromoterResponse(User user) {
        return new PromoterResponse(user.getId(), user.getName());
    }

    public PromoterDetailsResponse toPromoterDetails(User user) {
        return new PromoterDetailsResponse(user.getId(), user.getName(), user.isActive());
    }

    public UpdatedUserResponse toUpdatedResponse(User user, int canceledVisits) {
        return new UpdatedUserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.isActive(),
                user.getCreatedAt(),
                canceledVisits);
    }
}
