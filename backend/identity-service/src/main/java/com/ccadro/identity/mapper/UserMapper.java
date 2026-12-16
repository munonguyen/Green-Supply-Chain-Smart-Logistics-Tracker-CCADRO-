package com.ccadro.identity.mapper;

import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.ccadro.identity.dto.request.UserCreationRequest;
import com.ccadro.identity.dto.request.UserUpdateRequest;
import com.ccadro.identity.dto.response.UserResponse;
import com.ccadro.identity.entity.User;

@Mapper(
        componentModel = "spring",
        uses = {RoleMapper.class})
public interface UserMapper {
    @Mapping(target = "roles", ignore = true)
    User toEntity(UserCreationRequest request);

    UserResponse toResponse(User user);

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "firstName", source = "firstName")
    @Mapping(target = "lastName", source = "lastName")
    @Mapping(target = "email", source = "email")
    @Mapping(target = "phoneNumber", source = "phoneNumber")
    UserUpdateRequest toOwnProfileUpdate(UserUpdateRequest input);
}
