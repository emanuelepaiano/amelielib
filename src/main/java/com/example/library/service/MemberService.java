package com.example.library.service;

import com.example.library.model.Member;
import com.example.library.repository.MemberRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
public class MemberService {

    @Autowired
    private MemberRepository memberRepository;

    public List<Member> findAll() {
        return memberRepository.findAll();
    }

    public Member findById(Long id) {
        return memberRepository.findById(id).orElse(null);
    }

    public Member save(Member member) {
        return memberRepository.save(member);
    }

    public Member update(Long id, String firstName, String lastName,
                        String email, String phone) {
        Member member = findById(id);
        if (member == null) {
            return null;
        }
        member.setFirstName(firstName);
        member.setLastName(lastName);
        member.setEmail(email);
        member.setPhone(phone);
        return save(member);
    }

    public void delete(Long id) {
        memberRepository.deleteById(id);
    }

    public List<Member> findActive() {
        return memberRepository.findAll().stream()
                .filter(m -> m.isActive())
                .toList();
    }
}
