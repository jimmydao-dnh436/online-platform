package com.project.online_platform.course.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.dto.response.AssistedCourseItem;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseTeamMember;
import com.project.online_platform.course.repository.CourseRepository;
import com.project.online_platform.course.repository.CourseTeamMemberRepository;
import com.project.online_platform.shared.web.Pages;
import com.project.online_platform.user.UserApi;

/** The courses the caller helps to teach. The list is the caller's own memberships, so no permission gates it. */
@Service
public class AssistedCourseService {

    private static final int MAX_PAGE_SIZE = 50;

    private final CourseTeamMemberRepository members;
    private final CourseRepository courses;
    private final UserApi users;

    public AssistedCourseService(CourseTeamMemberRepository members, CourseRepository courses, UserApi users) {
        this.members = members;
        this.courses = courses;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public PageResponse<AssistedCourseItem> list(UUID userId, int page, int size) {
        int pageSize = size < 1 ? 20 : Math.min(size, MAX_PAGE_SIZE);
        Page<CourseTeamMember> memberships = members.findByUserIdOrderByAddedAtDescIdDesc(userId,
                PageRequest.of(Pages.index(page, pageSize), pageSize));
        // One query each for the courses and the owner names of the page.
        Map<UUID, Course> byId = courses
                .findAllById(memberships.stream().map(CourseTeamMember::getCourseId).toList()).stream()
                .collect(Collectors.toMap(Course::getId, Function.identity()));
        List<UUID> owners = byId.values().stream().map(Course::getInstructorId).distinct().toList();
        Map<UUID, String> names = users.displayNames(owners);
        return PageResponse.of(memberships.map(member -> {
            Course course = byId.get(member.getCourseId());
            return new AssistedCourseItem(course.getId(), course.getTitle(), course.getSlug(), course.getThumbnailUrl(),
                    course.getStatus(), course.getCategory().getTitle(), names.get(course.getInstructorId()),
                    member.isCanGrade(), member.getAddedAt());
        }));
    }
}
