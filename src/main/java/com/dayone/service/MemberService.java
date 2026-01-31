package com.dayone.service;

import com.dayone.exception.impl.AlreadyExistUserException;
import com.dayone.exception.impl.InvalidAuthenticationException;
import com.dayone.model.Auth;
import com.dayone.model.constants.Authority;
import com.dayone.persist.MemberRepository;
import com.dayone.persist.entity.MemberEntity;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.List;

@Slf4j
@Service
@AllArgsConstructor
public class MemberService implements UserDetailsService {

    private final PasswordEncoder passwordEncoder;
    private final MemberRepository memberRepository;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        return this.memberRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("couldn't find user -> " + username));
    }

    public MemberEntity register(Auth.SignUp member) {
        if (this.memberRepository.existsByUsername(member.getUsername())) {
            throw new AlreadyExistUserException();
        }

        List<String> roles = member.getRoles();
        if (CollectionUtils.isEmpty(roles)) {
            roles = List.of(Authority.ROLE_READ.name(), Authority.ROLE_WRITE.name());
        }

        MemberEntity entity = member.toEntity();
        entity = MemberEntity.builder()
                .username(entity.getUsername())
                .password(this.passwordEncoder.encode(entity.getPassword()))
                .roles(roles)
                .build();

        return this.memberRepository.save(entity);
    }

    public MemberEntity authenticate(Auth.SignIn member) {
        var user = this.memberRepository.findByUsername(member.getUsername())
                .orElseThrow(InvalidAuthenticationException::new);

        if (!this.passwordEncoder.matches(member.getPassword(), user.getPassword())) {
            throw new InvalidAuthenticationException();
        }

        return user;
    }
}
